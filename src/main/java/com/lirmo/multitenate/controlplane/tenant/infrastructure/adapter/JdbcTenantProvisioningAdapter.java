package com.lirmo.multitenate.controlplane.tenant.infrastructure.adapter;

import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantProvisioningPort;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantDataSourceRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.*;

@Component
@RequiredArgsConstructor
@Slf4j
public class JdbcTenantProvisioningAdapter implements TenantProvisioningPort {

  private static final String CHECK_DATABASE_EXISTS_SQL = "SELECT 1 FROM pg_database WHERE datname = ?";

  private final @Qualifier("masterDataSource") DataSource masterDataSource;
  private final TenantDataSourceRegistry registry;

  @Override
  public void createDatabase(final DbName dbName) {

    try (Connection connection = this.masterDataSource.getConnection()) {
      connection.setAutoCommit(true); // CREATE DATABASE cannot run inside a transaction

      if (databaseExists(connection, dbName)) {

        log.info("Database '{}' already exists, skipping CREATE DATABASE (idempotent retry)", dbName.getValue());
        return;
      }

      try (Statement statement = connection.createStatement()) {
        statement.execute("CREATE DATABASE %s".formatted(dbName.getValue()));
      }
    } catch (final Exception e) {
      throw new RuntimeException("Failed to create database '%s'".formatted(dbName.getValue()), e);
    }
  }

  @Override
  public void migrateSchema(final String tenantId, final DbName dbName) {

    final DataSource tenantDataSource =
        this.registry.resolve(tenantId, () -> dbName);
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
