package com.lirmo.multitenate.configuration.tenantConfig;

import com.lirmo.multitenate.shared.tenancy.CurrentTenantId;
import org.springframework.stereotype.Component;

@Component
public class TenantContextCurrentTenantId implements CurrentTenantId {

  @Override
  public String require() {
    final String tenantId = TenantContext.getCurrentTenant();
    if (tenantId == null) {
      throw new IllegalStateException("No tenant context is set, so a tenant-scoped write has no tenant to belong to");
    }
    return tenantId;
  }
}
