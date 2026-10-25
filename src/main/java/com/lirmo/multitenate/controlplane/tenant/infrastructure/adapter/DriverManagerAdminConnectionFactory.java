package com.lirmo.multitenate.controlplane.tenant.infrastructure.adapter;

import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantDatasourceProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

@Component
@RequiredArgsConstructor
public class DriverManagerAdminConnectionFactory implements AdminConnectionFactory {

  private final TenantDatasourceProperties properties;

  @Override
  public Connection openConnection(final String host, final int port, final String database) throws SQLException {
    final String jdbcUrl = "jdbc:postgresql://%s:%d/%s".formatted(host, port, database);
    return DriverManager.getConnection(jdbcUrl, this.properties.adminUsername(), this.properties.adminPassword());
  }
}
