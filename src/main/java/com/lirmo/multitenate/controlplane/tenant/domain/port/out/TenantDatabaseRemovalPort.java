package com.lirmo.multitenate.controlplane.tenant.domain.port.out;

import com.lirmo.multitenate.controlplane.tenant.domain.model.RemovalOutcome;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantAccessTarget;

public interface TenantDatabaseRemovalPort {

  /**
   * Drops the tenant's database and its role, but only if no table in the database has a row in it. Can be repeated:
   * what is already gone is not an error.
   */
  RemovalOutcome removeIfUnused(TenantAccessTarget target);
}
