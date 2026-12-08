package com.lirmo.multitenate.controlplane.tenant.domain.model;

import java.time.Duration;
import java.util.Objects;

/**
 * How long a worker may hold a tenant before another may take over.
 */
public record ProvisioningPolicy(Duration lease) {

  public ProvisioningPolicy {
    Objects.requireNonNull(lease, "lease");
    if (lease.isZero() || lease.isNegative()) {
      throw new IllegalArgumentException("The provisioning lease must be longer than zero");
    }
  }
}
