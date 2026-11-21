package com.lirmo.multitenate.controlplane.authentication.infrastructure.tenants;

import com.lirmo.multitenate.controlplane.authentication.domain.port.out.TenantLookupPort;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantStatus;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
public class TenantLookupAdapter implements TenantLookupPort {

  private final TenantRepository tenantRepository;

  @Override
  public Optional<String> resolveActiveTenantId(final String companyCode) {
    return this.tenantRepository.findByCompanyCodeAndDeletedFalse(companyCode)
        .filter(tenant -> tenant.getStatus() == TenantStatus.ACTIVE)
        .map(Tenant::getId);
  }

  @Override
  public boolean isActive(final String tenantId) {
    return this.tenantRepository.findById(tenantId)
        .filter(tenant -> !Boolean.TRUE.equals(tenant.getDeleted()))
        .map(tenant -> tenant.getStatus() == TenantStatus.ACTIVE)
        .orElse(false);
  }
}
