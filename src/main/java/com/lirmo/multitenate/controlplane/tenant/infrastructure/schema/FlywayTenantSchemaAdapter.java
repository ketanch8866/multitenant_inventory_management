package com.lirmo.multitenate.controlplane.tenant.infrastructure.schema;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantSchemaMigrationException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.MigrationOutcome;
import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaVersion;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantMigrationTarget;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantSchemaPort;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantDatasourceProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Runs Flyway against one tenant database with the admin account, never through a request-path pool. A session-level
 * advisory lock on a separate connection keeps two instances from migrating the same database at once; if the process
 * dies, PostgreSQL ends the session and the lock goes with it.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class FlywayTenantSchemaAdapter implements TenantSchemaPort {

  /** The same key in every tenant database: advisory locks are per database, so one constant is enough. */
  public static final long ADVISORY_LOCK_KEY = 0x6D74_7363_6865_6D61L;

  private static final String LOCK_SQL = "SELECT pg_try_advisory_lock(?)";
  private static final String UNLOCK_SQL = "SELECT pg_advisory_unlock(?)";

  private final TenantDatasourceProperties admin;
  private final TenantSchemaProperties properties;

  @Override
  public MigrationOutcome migrate(final TenantMigrationTarget target) {
    final String url = jdbcUrl(target);
    try (Connection lockConnection = DriverManager.getConnection(
        url, this.admin.adminUsername(), this.admin.adminPassword())) {
      if (!tryLock(lockConnection)) {
        return new MigrationOutcome.LockedByAnotherInstance();
      }
      try {
        return new MigrationOutcome.Migrated(migrateWithFlyway(url));
      } finally {
        unlock(lockConnection);
      }
    } catch (final SQLException e) {
      throw new TenantSchemaMigrationException(
          "Could not migrate tenant database '%s'".formatted(target.dbName()), e);
    }
  }

  private SchemaVersion migrateWithFlyway(final String url) {
    final Flyway flyway = Flyway.configure()
        .dataSource(url, this.admin.adminUsername(), this.admin.adminPassword())
        .locations(this.properties.locations().toArray(String[]::new))
        .cleanDisabled(true)
        .validateOnMigrate(true)
        .outOfOrder(false)
        .load();
    flyway.migrate();
    final MigrationInfo current = flyway.info().current();
    if (current == null || current.getVersion() == null) {
      throw new TenantSchemaMigrationException("No tenant migration is applied after migrating");
    }
    return SchemaVersion.of(current.getVersion().getVersion());
  }

  private boolean tryLock(final Connection connection) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(LOCK_SQL)) {
      statement.setLong(1, ADVISORY_LOCK_KEY);
      try (ResultSet result = statement.executeQuery()) {
        return result.next() && result.getBoolean(1);
      }
    }
  }

  private void unlock(final Connection connection) {
    try (PreparedStatement statement = connection.prepareStatement(UNLOCK_SQL)) {
      statement.setLong(1, ADVISORY_LOCK_KEY);
      statement.execute();
    } catch (final SQLException e) {
      log.warn("Could not release the advisory lock explicitly; closing the connection releases it", e);
    }
  }

  private String jdbcUrl(final TenantMigrationTarget target) {
    return "jdbc:postgresql://%s:%d/%s?ApplicationName=multitenate-schema&connectTimeout=%d".formatted(
        target.host(), target.port(), target.dbName(), this.properties.connectTimeoutSeconds());
  }
}
