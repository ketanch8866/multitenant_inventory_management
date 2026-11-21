package com.lirmo.multitenate.controlplane.tenant.domain.model;

public sealed interface AccessOutcome {

  /** The tenant's role exists with the right privileges and its credentials are stored. */
  record Ready() implements AccessOutcome {
  }

  /** Another instance is working on this tenant database right now. */
  record LockedByAnotherInstance() implements AccessOutcome {
  }
}
