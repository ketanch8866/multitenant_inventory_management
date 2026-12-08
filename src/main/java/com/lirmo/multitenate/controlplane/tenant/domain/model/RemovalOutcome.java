package com.lirmo.multitenate.controlplane.tenant.domain.model;

/**
 * What came of an attempt to remove the database of a tenant that never became active.
 */
public sealed interface RemovalOutcome {

  /**
   * The database and the role are gone, or never existed.
   */
  record Removed() implements RemovalOutcome {
  }

  /**
   * The database holds data, so it was left exactly as it was.
   */
  record NotEmpty(String table) implements RemovalOutcome {
  }

  /**
   * Another instance is working on this tenant database right now.
   */
  record LockedByAnotherInstance() implements RemovalOutcome {
  }
}
