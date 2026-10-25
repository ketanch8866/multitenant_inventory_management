package com.lirmo.multitenate.controlplane.tenant.infrastructure.adapter;

import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantProvisioningPort;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantConnectionInfo;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantDataSourceRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.flywaydb.core.Flyway;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.*;

@Component
@RequiredArgsConstructor
@Slf4j
public class JdbcTenantProvisioningAdapter implements TenantProvisioningPort {

  private static final String CHECK_DATABASE_EXISTS_SQL = "SELECT 1 FROM pg_database WHERE datname = ?";
  private static final String ADMIN_MAINTENANCE_DATABASE = "postgres";

  private final AdminConnectionFactory adminConnectionFactory;
  private final TenantDataSourceRegistry registry;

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

    final DataSource tenantDataSource = this.registry.resolve(
        tenantId, () -> new TenantConnectionInfo(shard.getHost(), shard.getPort(), dbName));

    Flyway.configure()
        .dataSource(tenantDataSource)
        .locations("classpath:db/migration/tenant")
        .load()
        .migrate();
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
