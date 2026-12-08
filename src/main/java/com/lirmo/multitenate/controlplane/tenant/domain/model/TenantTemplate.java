package com.lirmo.multitenate.controlplane.tenant.domain.model;

import java.util.Objects;

/**
 * A finished, ready-to-copy tenant database on a shard: the tenant schema up to {@code version}, and nothing else.
 */
public record TenantTemplate(String dbName, SchemaVersion version) {

  public TenantTemplate {
    Objects.requireNonNull(dbName, "dbName");
    Objects.requireNonNull(version, "version");
  }
}
