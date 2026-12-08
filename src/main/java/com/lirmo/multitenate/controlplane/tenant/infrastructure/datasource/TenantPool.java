package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import java.sql.Connection;
import java.sql.SQLException;

/** What the request path needs of a tenant's connection pool; the seam that lets tests do without a database. */
public interface TenantPool {

  Connection getConnection() throws SQLException;

  boolean isClosed();

  void close();
}
