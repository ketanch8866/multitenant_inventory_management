package com.lirmo.multitenate.controlplane.tenant.application.usecases;


import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantLookupHelper;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.GetTenantUseCase;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
import com.lirmo.multitenate.shared.models.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class GetTenantService implements GetTenantUseCase {

  private final TenantLookupHelper lookupHelper;
  private final TenantRepository tenantRepository;

  @Override
  public Tenant getTenant(final String tenantId) {
    return this.lookupHelper.requireTenant(tenantId);
  }

  @Override
  public PageResult<Tenant> listTenants(final int page, final int size) {
    return this.tenantRepository.findAll(page, size);
  }
}