package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import com.zaxxer.hikari.HikariDataSource;

import java.sql.Connection;
import java.sql.SQLException;

final class HikariTenantPool implements TenantPool {

  private final HikariDataSource pool;

  HikariTenantPool(final HikariDataSource pool) {
    this.pool = pool;
  }

  @Override
  public Connection getConnection() throws SQLException {
    return this.pool.getConnection();
  }

  @Override
  public boolean isClosed() {
    return this.pool.isClosed();
  }

  @Override
  public void close() {
    this.pool.close();
  }
}
