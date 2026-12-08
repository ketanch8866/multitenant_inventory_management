package com.lirmo.multitenate.controlplane.tenant.infrastructure.access;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantAccessException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.*;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantDatabaseRemovalPort;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.adapter.AdminConnectionFactory;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.schema.FlywayTenantSchemaAdapter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Drops the database and role of a tenant, after looking inside. The look takes the same advisory lock the migrator
 * takes, so nothing else is working on the database meanwhile, and it covers every table the database has, not a list
 * that could go stale: one row anywhere and nothing is dropped. The names are checked again here, so this can drop
 * nothing but a tenant database and a tenant role.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PostgresTenantDatabaseRemover implements TenantDatabaseRemovalPort {

  private static final String MAINTENANCE_DATABASE = "postgres";
  private static final String DATABASE_EXISTS_SQL = "SELECT 1 FROM pg_database WHERE datname = ?";
  private static final String TABLES_SQL = """
      SELECT c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
       WHERE n.nspname = 'public' AND c.relkind = 'r' AND c.relname <> 'flyway_schema_history'
       ORDER BY c.relname
      """;
  private static final String LOCK_SQL = "SELECT pg_try_advisory_lock(?)";
  private static final String UNLOCK_SQL = "SELECT pg_advisory_unlock(?)";

  private final AdminConnectionFactory admin;

  private static boolean databaseExists(final Connection connection, final DbName name) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(DATABASE_EXISTS_SQL)) {
      statement.setString(1, name.getValue());
      try (ResultSet result = statement.executeQuery()) {
        return result.next();
      }
    }
  }

  private static Optional<String> firstTableWithRows(final Connection connection) throws SQLException {
    final List<String> tables = new ArrayList<>();
    try (PreparedStatement statement = connection.prepareStatement(TABLES_SQL); ResultSet result = statement.executeQuery()) {
      while (result.next()) {
        tables.add(result.getString(1));
      }
    }
    for (final String table : tables) {
      try (Statement statement = connection.createStatement();
           ResultSet result = statement.executeQuery("SELECT EXISTS (SELECT 1 FROM public." + quote(table) + ")")) {
        result.next();
        if (result.getBoolean(1)) {
          return Optional.of(table);
        }
      }
    }
    return Optional.empty();
  }

  private static String quote(final String identifier) {
    return "\"" + identifier.replace("\"", "\"\"") + "\"";
  }

  private static boolean tryLock(final Connection connection) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(LOCK_SQL)) {
      statement.setLong(1, FlywayTenantSchemaAdapter.ADVISORY_LOCK_KEY);
      try (ResultSet result = statement.executeQuery()) {
        result.next();
        return result.getBoolean(1);
      }
    }
  }

  private static void unlock(final Connection connection) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(UNLOCK_SQL)) {
      statement.setLong(1, FlywayTenantSchemaAdapter.ADVISORY_LOCK_KEY);
      statement.execute();
    }
  }

  @Override
  public RemovalOutcome removeIfUnused(final TenantAccessTarget target) {
    final TenantMigrationTarget database = target.database();
    final DbName name = DbName.ofRaw(database.dbName());
    final TenantRoleName role = TenantRoleName.forTenant(target.tenantId());
    try {
      final Optional<RemovalOutcome> refusal = inspect(database, name);
      if (refusal.isPresent()) {
        return refusal.get();
      }
      drop(database, name, role);
      log.warn("Tenant database and role removed - tenantId: {}, database: {}", target.tenantId(), name.getValue());
      return new RemovalOutcome.Removed();
    } catch (final SQLException e) {
      throw new TenantAccessException("Could not remove the database of tenant " + target.tenantId(), e);
    }
  }

  private Optional<RemovalOutcome> inspect(final TenantMigrationTarget database, final DbName name) throws SQLException {
    try (Connection maintenance = this.admin.openConnection(database.host(), database.port(), MAINTENANCE_DATABASE)) {
      if (!databaseExists(maintenance, name)) {
        return Optional.empty();
      }
    }
    try (Connection tenant = this.admin.openConnection(database.host(), database.port(), name.getValue())) {
      if (!tryLock(tenant)) {
        return Optional.of(new RemovalOutcome.LockedByAnotherInstance());
      }
      try {
        return firstTableWithRows(tenant).<RemovalOutcome>map(RemovalOutcome.NotEmpty::new);
      } finally {
        unlock(tenant);
      }
    }
  }

  private void drop(final TenantMigrationTarget database, final DbName name, final TenantRoleName role) throws SQLException {
    try (Connection maintenance = this.admin.openConnection(database.host(), database.port(), MAINTENANCE_DATABASE);
         Statement statement = maintenance.createStatement()) {
      maintenance.setAutoCommit(true);
      statement.execute("DROP DATABASE IF EXISTS \"%s\" WITH (FORCE)".formatted(name.getValue()));
      statement.execute("DROP ROLE IF EXISTS \"%s\"".formatted(role.value()));
    }
  }
}
