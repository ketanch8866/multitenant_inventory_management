package com.lirmo.multitenate.controlplane.tenant.domain.model;

import java.util.regex.Pattern;

/**
 * Where one tenant database lives. The parts end up in a JDBC URL, so they are checked here instead of trusting
 * whatever the shard and tenant rows contain.
 */
public record TenantMigrationTarget(String host, int port, String dbName) {

  private static final Pattern HOST = Pattern.compile("^[A-Za-z0-9]([A-Za-z0-9._-]{0,251}[A-Za-z0-9])?$");
  private static final Pattern DB_NAME = Pattern.compile("^[a-z0-9_]{1,63}$");

  public TenantMigrationTarget {
    if (host == null || !HOST.matcher(host).matches()) {
      throw new IllegalArgumentException("Not a usable shard host name");
    }
    if (port < 1 || port > 65_535) {
      throw new IllegalArgumentException("Not a usable shard port");
    }
    if (dbName == null || !DB_NAME.matcher(dbName).matches()) {
      throw new IllegalArgumentException("Not a usable tenant database name");
    }
  }
}
