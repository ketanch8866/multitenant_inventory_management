package com.lirmo.multitenate.controlplane.tenant.domain.model;

import java.util.Objects;

/**
 * Names one running instance in the leases it holds, so a lease can be told apart from another instance's.
 */
public record ProvisioningWorkerId(String value) {

  private static final int MAX_LENGTH = 100;

  public ProvisioningWorkerId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank() || value.length() > MAX_LENGTH) {
      throw new IllegalArgumentException("A worker id is 1 to " + MAX_LENGTH + " characters");
    }
  }
}
