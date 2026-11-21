package com.lirmo.multitenate.controlplane.tenant.domain.model;

import java.util.Objects;

/** A tenant together with where its database lives. */
public record TenantAccessTarget(String tenantId, TenantMigrationTarget database) {

  public TenantAccessTarget {
    if (tenantId == null || tenantId.isBlank()) {
      throw new IllegalArgumentException("A tenant id is required");
    }
    Objects.requireNonNull(database, "database");
  }
}
