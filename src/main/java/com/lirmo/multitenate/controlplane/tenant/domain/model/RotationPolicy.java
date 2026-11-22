package com.lirmo.multitenate.controlplane.tenant.domain.model;

import java.time.Duration;
import java.util.Objects;

/**
 * When a tenant database password counts as old, and how many tenants one scheduled run rotates. A maximum age of zero
 * is allowed on purpose: it rotates every password, which also re-encrypts all of them with the current key.
 */
public record RotationPolicy(Duration maxAge, int batchSize) {

  public RotationPolicy {
    Objects.requireNonNull(maxAge, "maxAge");
    if (maxAge.isNegative()) {
      throw new IllegalArgumentException("The maximum password age must not be negative");
    }
    if (batchSize < 1) {
      throw new IllegalArgumentException("At least one tenant per rotation run is required");
    }
  }
}
