package com.lirmo.multitenate.controlplane.tenant.domain.model;

import java.util.Optional;

/**
 * What provisioning does, in order. Each step can be run again without harm, which is what makes resuming safe.
 */
public enum ProvisioningStep {
  CREATE_DATABASE,
  /**
   * Brings the schema up to date and gives the tenant its database role, which the migrator prepares together.
   */
  MIGRATE_SCHEMA,
  SEED_ADMIN;

  public static ProvisioningStep first() {
    return CREATE_DATABASE;
  }

  /**
   * The step after this one, or nothing when this is the last.
   */
  public Optional<ProvisioningStep> next() {
    final ProvisioningStep[] all = values();
    return ordinal() + 1 < all.length ? Optional.of(all[ordinal() + 1]) : Optional.empty();
  }
}
