package com.lirmo.multitenate.controlplane.tenant.application.usecases;

import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantLookupHelper;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.ActivateTenantUseCase;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ActivateTenantService implements ActivateTenantUseCase {
  private final TenantLookupHelper lookupHelper;
  private final TenantRepository tenantRepository;

  @Override
  public Tenant activateTenant(final String tenantId, final String updatedBy) {
    final Tenant tenant = this.lookupHelper.requireTenant(tenantId);
    return this.tenantRepository.save(tenant.activate(updatedBy));
  }
}
