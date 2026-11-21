package com.lirmo.multitenate.controlplane.tenant.application.usecases;

import com.lirmo.multitenate.controlplane.authentication.domain.port.in.RefreshTokenUseCase;
import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantLookupHelper;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.DeactivateTenantUseCase;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantDataSourceRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DeactivateTenantService implements DeactivateTenantUseCase {
  private final TenantLookupHelper lookupHelper;
  private final TenantRepository tenantRepository;
  private final TenantDataSourceRegistry registry;
  private final RefreshTokenUseCase refreshTokens;

  @Override
  public Tenant deactivateTenant(final String tenantId, final String updatedBy) {
    final Tenant tenant = this.lookupHelper.requireTenant(tenantId);
    final Tenant saved = this.tenantRepository.save(tenant.deactivate(updatedBy));
    this.registry.evict(tenantId);
    this.refreshTokens.revokeSessionsOfTenant(tenantId);
    return saved;
  }
}