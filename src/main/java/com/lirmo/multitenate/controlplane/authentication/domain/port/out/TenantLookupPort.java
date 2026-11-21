package com.lirmo.multitenate.controlplane.authentication.domain.port.out;

import java.util.Optional;

public interface TenantLookupPort {

  Optional<String> resolveActiveTenantId(String companyCode);

  /**
   * True while the tenant exists and is ACTIVE; users of a suspended or deleted tenant must not keep refreshing.
   */
  boolean isActive(String tenantId);
}

