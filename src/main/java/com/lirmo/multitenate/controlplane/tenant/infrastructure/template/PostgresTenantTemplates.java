package com.lirmo.multitenate.controlplane.tenant.infrastructure.template;

import com.lirmo.multitenate.controlplane.tenant.domain.model.MigrationOutcome;
import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaVersion;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TemplateBuild;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantMigrationTarget;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantTemplate;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantSchemaPort;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantTemplatePort;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.adapter.AdminConnectionFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Builds, finds and retires template databases with the admin account, the way provisioning does. A template is built
 * under a temporary name and takes its real name only when it is complete, so "a database of that name exists and is
 * flagged as a template" is the whole definition of ready, and nothing needs a record of it in the master database.
 * The flags also keep it safe: nobody can connect to it, which would make copying fail, and it cannot be dropped by a
 * stray DROP DATABASE.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PostgresTenantTemplates implements TenantTemplatePort {

  /**
   * Held on a maintenance connection while a template is built, so two instances never build the same one. Advisory
   * locks belong to one database; this one lives in the maintenance database, the migrator's lives inside each tenant
   * database, so the two cannot meet.
   */
  static final long BUILD_LOCK_KEY = 0x6D74_7470_6C61_7465L;

  private static final String MAINTENANCE_DATABASE = "postgres";
  private static final String READY_TEMPLATES_SQL =
      "SELECT datname FROM pg_database WHERE datistemplate AND datname ~ '" + TemplateNames.READY_NAME_REGEX + "'";
  private static final String IS_TEMPLATE_SQL =
      "SELECT EXISTS (SELECT 1 FROM pg_database WHERE datname = ? AND datistemplate)";
  private static final String LOCK_SQL = "SELECT pg_try_advisory_lock(?)";
  private static final String UNLOCK_SQL = "SELECT pg_advisory_unlock(?)";
  private static final Pattern SAFE_NAME = Pattern.compile("^[a-z0-9_]{1,63}$");

  private final AdminConnectionFactory admin;
  private final TenantSchemaPort schema;

  @Override
  public Optional<TenantTemplate> newestReadyUpTo(final Shard shard, final SchemaVersion version) {
    try (Connection connection = open(shard)) {
      return readyTemplates(connection).stream()
          .filter(template -> template.version().compareTo(version) <= 0)
          .max(Comparator.comparing(TenantTemplate::version));
    } catch (final SQLException e) {
      throw new IllegalStateException(
          "Could not list the templates on shard '%s'".formatted(shard.getShardKey()), e);
    }
  }

  @Override
  public TemplateBuild ensure(final Shard shard, final SchemaVersion version) {
    final String ready = TemplateNames.ready(version);
    try (Connection maintenance = open(shard)) {
      if (isTemplate(maintenance, ready)) {
        return TemplateBuild.ALREADY_READY;
      }
      if (!tryLock(maintenance)) {
        return TemplateBuild.BUSY;
      }
      try {
        if (isTemplate(maintenance, ready)) { // another instance finished between the check and the lock
          return TemplateBuild.ALREADY_READY;
        }
        build(shard, maintenance, version);
        return TemplateBuild.BUILT;
      } finally {
        unlock(maintenance);
      }
    } catch (final SQLException e) {
      throw new IllegalStateException(
          "Could not build template '%s' on shard '%s'".formatted(ready, shard.getShardKey()), e);
    }
  }

  @Override
  public int retire(final Shard shard, final SchemaVersion version, final int keep) {
    try (Connection connection = open(shard)) {
      final List<TenantTemplate> unneeded = readyTemplates(connection).stream()
          .filter(template -> template.version().compareTo(version) <= 0)
          .sorted(Comparator.comparing(TenantTemplate::version).reversed())
          .skip(Math.max(keep, 1))
          .toList();
      int dropped = 0;
      for (final TenantTemplate template : unneeded) {
        if (drop(connection, shard, template)) {
          dropped++;
        }
      }
      return dropped;
    } catch (final SQLException e) {
      throw new IllegalStateException(
          "Could not retire templates on shard '%s'".formatted(shard.getShardKey()), e);
    }
  }

  private void build(final Shard shard, final Connection maintenance, final SchemaVersion version) throws SQLException {
    final String ready = TemplateNames.ready(version);
    final String building = TemplateNames.building(version);
    final long started = System.nanoTime();
    dropDatabase(maintenance, building); // what a build that died halfway left behind, if anything
    execute(maintenance, "CREATE DATABASE %s".formatted(quote(building)));
    try {
      migrate(shard, building, version);
      execute(maintenance, "ALTER DATABASE %s WITH IS_TEMPLATE true ALLOW_CONNECTIONS false".formatted(quote(building)));
      execute(maintenance, "ALTER DATABASE %s RENAME TO %s".formatted(quote(building), quote(ready)));
    } catch (final SQLException | RuntimeException e) {
      dropQuietly(maintenance, building);
      throw e;
    }
    log.info("Built template '{}' (schema {}) on shard [{}] in {} ms",
        ready, version, shard.getShardKey(), (System.nanoTime() - started) / 1_000_000);
  }

  private void migrate(final Shard shard, final String building, final SchemaVersion version) {
    final MigrationOutcome outcome =
        this.schema.migrate(new TenantMigrationTarget(shard.getHost(), shard.getPort(), building));
    if (!(outcome instanceof MigrationOutcome.Migrated migrated)) {
      throw new IllegalStateException("The template build database '%s' was locked by another session".formatted(building));
    }
    if (migrated.version().compareTo(version) != 0) {
      throw new IllegalStateException(
          "The template build ended at schema %s but %s was expected".formatted(migrated.version(), version));
    }
  }

  private boolean drop(final Connection connection, final Shard shard, final TenantTemplate template) {
    final String name = quote(template.dbName());
    try {
      execute(connection, "ALTER DATABASE %s WITH IS_TEMPLATE false".formatted(name));
      try {
        execute(connection, "DROP DATABASE %s".formatted(name));
      } catch (final SQLException e) {
        execute(connection, "ALTER DATABASE %s WITH IS_TEMPLATE true".formatted(name)); // still usable; try again later
        throw e;
      }
      log.info("Retired template '{}' (schema {}) on shard [{}]", template.dbName(), template.version(), shard.getShardKey());
      return true;
    } catch (final SQLException e) {
      log.warn("Could not retire template '{}' on shard [{}]: {}", template.dbName(), shard.getShardKey(), e.getMessage());
      return false;
    }
  }

  private List<TenantTemplate> readyTemplates(final Connection connection) throws SQLException {
    final List<TenantTemplate> found = new ArrayList<>();
    try (Statement statement = connection.createStatement();
         ResultSet rows = statement.executeQuery(READY_TEMPLATES_SQL)) {
      while (rows.next()) {
        final String name = rows.getString(1);
        TemplateNames.versionOf(name).ifPresent(version -> found.add(new TenantTemplate(name, version)));
      }
    }
    return found;
  }

  private boolean isTemplate(final Connection connection, final String name) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(IS_TEMPLATE_SQL)) {
      statement.setString(1, name);
      try (ResultSet result = statement.executeQuery()) {
        return result.next() && result.getBoolean(1);
      }
    }
  }

  /** A database that is flagged as a template cannot be dropped, so the flag comes off first. */
  private void dropDatabase(final Connection connection, final String name) throws SQLException {
    if (isTemplate(connection, name)) {
      execute(connection, "ALTER DATABASE %s WITH IS_TEMPLATE false".formatted(quote(name)));
    }
    execute(connection, "DROP DATABASE IF EXISTS %s WITH (FORCE)".formatted(quote(name)));
  }

  private void dropQuietly(final Connection connection, final String name) {
    try {
      dropDatabase(connection, name);
    } catch (final SQLException e) {
      log.warn("Could not remove the unfinished template database '{}'; the next build removes it: {}", name, e.getMessage());
    }
  }

  private boolean tryLock(final Connection connection) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(LOCK_SQL)) {
      statement.setLong(1, BUILD_LOCK_KEY);
      try (ResultSet result = statement.executeQuery()) {
        return result.next() && result.getBoolean(1);
      }
    }
  }

  private void unlock(final Connection connection) {
    try (PreparedStatement statement = connection.prepareStatement(UNLOCK_SQL)) {
      statement.setLong(1, BUILD_LOCK_KEY);
      statement.execute();
    } catch (final SQLException e) {
      log.warn("Could not release the template build lock explicitly; closing the connection releases it", e);
    }
  }

  private Connection open(final Shard shard) throws SQLException {
    final Connection connection =
        this.admin.openConnection(shard.getHost(), shard.getPort(), MAINTENANCE_DATABASE);
    try {
      connection.setAutoCommit(true); // CREATE and DROP DATABASE cannot run inside a transaction
    } catch (final SQLException e) {
      connection.close();
      throw e;
    }
    return connection;
  }

  private void execute(final Connection connection, final String sql) throws SQLException {
    try (Statement statement = connection.createStatement()) {
      statement.execute(sql);
    }
  }

  private static String quote(final String name) {
    if (!SAFE_NAME.matcher(name).matches()) {
      throw new IllegalArgumentException("Not a database name this class creates: " + name);
    }
    return "\"" + name + "\"";
  }
}
