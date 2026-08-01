package com.lirmo.multitenate.controlplane.tenant.application.usecases.support;


import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TenantLookupHelper {

  private final TenantRepository tenantRepository;

  public Tenant requireTenant(final String tenantId) {
    final Tenant tenant = this.tenantRepository.findById(tenantId)
        .orElseThrow(() -> new ResourceNotFoundException("Tenant not found: " + tenantId));

    if (Boolean.TRUE.equals(tenant.getDeleted())) {
      throw new ResourceNotFoundException("Tenant not found: " + tenantId);
    }
    return tenant;
  }
}
