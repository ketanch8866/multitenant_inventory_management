package com.lirmo.multitenate.controlplane.tenant.application.usecases;

import com.lirmo.multitenate.controlplane.authentication.domain.port.in.RefreshTokenUseCase;
import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantLookupHelper;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.DeleteTenantUseCase;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantDataSourceRegistry;
import com.lirmo.multitenate.shared.transaction.ControlPlaneTransactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
@ControlPlaneTransactional

public class DeleteTenantService implements DeleteTenantUseCase {
  private final TenantLookupHelper lookupHelper;
  private final TenantRepository tenantRepository;
  private final TenantDataSourceRegistry registry;
  private final RefreshTokenUseCase refreshTokens;

  @Override
  public void deleteTenant(final String tenantId, final String deletedBy) {
    final Tenant tenant = this.lookupHelper.requireTenant(tenantId);
    this.tenantRepository.save(tenant.softDelete(deletedBy));
    this.registry.evict(tenantId);
    this.refreshTokens.revokeSessionsOfTenant(tenantId);
    log.warn("Tenant soft-deleted (physical database NOT dropped) - tenantId: {}, by: {}", tenantId, deletedBy);
  }
}