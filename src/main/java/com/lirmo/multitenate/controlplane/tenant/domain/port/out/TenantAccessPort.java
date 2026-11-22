package com.lirmo.multitenate.controlplane.tenant.domain.port.out;

import com.lirmo.multitenate.controlplane.tenant.domain.model.AccessOutcome;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantAccessTarget;

public interface TenantAccessPort {

  /**
   * Makes sure the tenant has its own database role, with rights to use its own database and nothing else, and that
   * the role's credentials are stored. Safe to repeat; it also brings the role's rights up to date with any tables a
   * migration has added since.
   */
  AccessOutcome ensureAccess(TenantAccessTarget target);

  /**
   * Gives the tenant's role a new random password and stores it. A rotation that was interrupted earlier is finished
   * instead. Either way a crash at any point is repaired by the next call to this method or to {@link #ensureAccess}.
   */
  AccessOutcome rotatePassword(TenantAccessTarget target);
}
