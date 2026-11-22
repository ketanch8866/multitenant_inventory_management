package com.lirmo.multitenate.controlplane.tenant.infrastructure.access;

import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantCredentialVault;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantAccessException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.*;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.DbPasswordGenerator;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantAccessPort;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantDatasourceProperties;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.schema.FlywayTenantSchemaAdapter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.sql.*;
import java.util.List;
import java.util.Optional;

/**
 * Creates the tenant's role and sets its privileges with the admin account, on connections of its own. The same
 * advisory lock the schema migrator uses is taken on the tenant database first, so schema work and access work on one
 * tenant never overlap, on this instance or another. Order matters in one place: the role's password is stored only
 * after the role has it, so a stored password always works; if storing fails, the next run sets a new one. A rotation
 * works the other way round, because the stored password already works and must not be lost: the new password is
 * recorded as pending first, then given to the role, then promoted, and an interrupted rotation is finished the next
 * time anything touches the tenant.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PostgresTenantAccessAdapter implements TenantAccessPort {

  private static final String MAINTENANCE_DATABASE = "postgres";

  private final TenantDatasourceProperties admin;
  private final TenantAccessProperties properties;
  private final TenantCredentialVault vault;
  private final DbPasswordGenerator passwords;

  private static void run(final Connection connection, final List<String> statements) throws SQLException {
    try (Statement statement = connection.createStatement()) {
      for (final String sql : statements) {
        statement.execute(sql);
      }
    }
  }

  @Override
  public AccessOutcome ensureAccess(final TenantAccessTarget target) {
    return withLock(target, false);
  }

  @Override
  public AccessOutcome rotatePassword(final TenantAccessTarget target) {
    return withLock(target, true);
  }

  private AccessOutcome withLock(final TenantAccessTarget target, final boolean rotate) {
    final TenantMigrationTarget database = target.database();
    final TenantRoleName role = TenantRoleName.forTenant(target.tenantId());
    try (Connection tenantConnection = open(database, database.dbName())) {
      if (!tryLock(tenantConnection)) {
        return new AccessOutcome.LockedByAnotherInstance();
      }
      try {
        prepare(target, role, tenantConnection, rotate);
        return new AccessOutcome.Ready();
      } finally {
        unlock(tenantConnection);
      }
    } catch (final SQLException e) {
      throw new TenantAccessException(
          "Could not prepare database access for tenant database '%s'".formatted(database.dbName()), e);
    }
  }

  private void prepare(
      final TenantAccessTarget target, final TenantRoleName role, final Connection tenantConnection,
      final boolean rotate) throws SQLException {
    final String tenantId = target.tenantId();
    final Optional<String> interrupted = this.vault.pendingPassword(tenantId);
    final Optional<TenantDbCredentials> stored = this.vault.find(tenantId);
    if (interrupted.isPresent()) {
      applyRole(target, role, tenantConnection, interrupted.get(), true);
      this.vault.completeRotation(tenantId);
      log.info("Interrupted password rotation completed - tenantId: {}", tenantId);
    } else if (stored.isEmpty()) {
      final String password = this.passwords.next();
      applyRole(target, role, tenantConnection, password, true);
      this.vault.store(tenantId, new TenantDbCredentials(role.value(), password));
      log.info("Tenant database role created - tenantId: {}, role: {}", tenantId, role.value());
    } else if (rotate) {
      final String password = this.passwords.next();
      this.vault.beginRotation(tenantId, password);
      applyRole(target, role, tenantConnection, password, true);
      this.vault.completeRotation(tenantId);
      log.info("Tenant database password rotated - tenantId: {}", tenantId);
    } else {
      applyRole(target, role, tenantConnection, stored.get().password(), false);
    }
  }

  private void applyRole(
      final TenantAccessTarget target, final TenantRoleName role, final Connection tenantConnection,
      final String password, final boolean setPassword) throws SQLException {
    final TenantAccessPolicy policy = this.properties.policy();
    final TenantMigrationTarget database = target.database();
    try (Connection maintenance = open(database, MAINTENANCE_DATABASE)) {
      ensureRole(maintenance, role, password, setPassword, policy);
      run(maintenance, TenantAccessSql.databaseRules(role, database.dbName()));
    }
    run(tenantConnection, TenantAccessSql.schemaRules(role));
    if (historyTableExists(tenantConnection)) {
      run(tenantConnection, List.of(TenantAccessSql.withdrawMigrationHistory(role)));
    }
  }

  private void ensureRole(
      final Connection maintenance, final TenantRoleName role, final String password, final boolean newPassword,
      final TenantAccessPolicy policy) throws SQLException {
    if (!roleExists(maintenance, role)) {
      run(maintenance, List.of(TenantAccessSql.createRole(role, password, policy)));
    } else if (newPassword) {
      run(maintenance, List.of(TenantAccessSql.setPassword(role, password)));
    }
    run(maintenance, TenantAccessSql.roleSettings(role, policy));
  }

  private boolean roleExists(final Connection connection, final TenantRoleName role) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(TenantAccessSql.ROLE_EXISTS)) {
      statement.setString(1, role.value());
      try (ResultSet result = statement.executeQuery()) {
        return result.next();
      }
    }
  }

  private boolean historyTableExists(final Connection connection) throws SQLException {
    try (Statement statement = connection.createStatement();
         ResultSet result = statement.executeQuery(TenantAccessSql.HISTORY_TABLE_EXISTS)) {
      return result.next() && result.getBoolean(1);
    }
  }

  private boolean tryLock(final Connection connection) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement("SELECT pg_try_advisory_lock(?)")) {
      statement.setLong(1, FlywayTenantSchemaAdapter.ADVISORY_LOCK_KEY);
      try (ResultSet result = statement.executeQuery()) {
        return result.next() && result.getBoolean(1);
      }
    }
  }

  private void unlock(final Connection connection) {
    try (PreparedStatement statement = connection.prepareStatement("SELECT pg_advisory_unlock(?)")) {
      statement.setLong(1, FlywayTenantSchemaAdapter.ADVISORY_LOCK_KEY);
      statement.execute();
    } catch (final SQLException e) {
      log.warn("Could not release the advisory lock explicitly; closing the connection releases it", e);
    }
  }

  private Connection open(final TenantMigrationTarget target, final String database) throws SQLException {
    final String url = "jdbc:postgresql://%s:%d/%s?ApplicationName=multitenate-access&connectTimeout=%d".formatted(
        target.host(), target.port(), database, this.properties.connectTimeoutSeconds());
    return DriverManager.getConnection(url, this.admin.adminUsername(), this.admin.adminPassword());
  }
}
