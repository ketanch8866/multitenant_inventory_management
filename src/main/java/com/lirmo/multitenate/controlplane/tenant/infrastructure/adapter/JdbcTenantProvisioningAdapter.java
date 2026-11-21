package com.lirmo.multitenate.controlplane.tenant.infrastructure.adapter;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantSchemaMigrationException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;
import com.lirmo.multitenate.controlplane.tenant.domain.model.MigrationOutcome;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantMigrationTarget;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.MigrateTenantSchemasUseCase;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantProvisioningPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.sql.*;

@Component
@RequiredArgsConstructor
@Slf4j
public class JdbcTenantProvisioningAdapter implements TenantProvisioningPort {

  private static final String CHECK_DATABASE_EXISTS_SQL = "SELECT 1 FROM pg_database WHERE datname = ?";
  private static final String ADMIN_MAINTENANCE_DATABASE = "postgres";

  private final AdminConnectionFactory adminConnectionFactory;
  private final MigrateTenantSchemasUseCase schemaMigrator;

  @Override
  public void createDatabase(final DbName dbName, final Shard shard) {

    try (Connection connection = this.adminConnectionFactory.openConnection(
        shard.getHost(), shard.getPort(), ADMIN_MAINTENANCE_DATABASE)) {

      connection.setAutoCommit(true); // CREATE DATABASE cannot run inside a transaction

      if (databaseExists(connection, dbName)) {
        log.info("Database '{}' already exists on shard [{}], skipping CREATE DATABASE (idempotent retry)",
            dbName.getValue(), shard.getShardKey());
        return;
      }

      try (Statement statement = connection.createStatement()) {
        statement.execute("CREATE DATABASE %s".formatted(dbName.getValue()));
      }
      log.info("Created database '{}' on shard [{}] ({}:{})",
          dbName.getValue(), shard.getShardKey(), shard.getHost(), shard.getPort());

    } catch (final Exception e) {
      throw new RuntimeException("Failed to create database '%s' on shard '%s'"
          .formatted(dbName.getValue(), shard.getShardKey()), e);
    }
  }

  @Override
  public void migrateSchema(final String tenantId, final DbName dbName, final Shard shard) {

    final MigrationOutcome outcome = this.schemaMigrator.migrateOne(
        tenantId, new TenantMigrationTarget(shard.getHost(), shard.getPort(), dbName.getValue()));
    if (!(outcome instanceof MigrationOutcome.Migrated)) {
      throw new TenantSchemaMigrationException(
          "The database of tenant '%s' is being migrated by another instance".formatted(tenantId));
    }
  }

  private boolean databaseExists(final Connection connection, final DbName dbName) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(CHECK_DATABASE_EXISTS_SQL)) {
      statement.setString(1, dbName.getValue());
      try (ResultSet resultSet = statement.executeQuery()) {
        return resultSet.next();
      }
    }
  }
}
