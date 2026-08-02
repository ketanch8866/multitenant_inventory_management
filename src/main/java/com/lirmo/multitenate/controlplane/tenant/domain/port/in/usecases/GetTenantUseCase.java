package com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases;

import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantSlug;
import com.lirmo.multitenate.shared.models.PageResult;


public interface GetTenantUseCase {
  Tenant getTenant(final String tenantId);
  
  Tenant getTenantBySlug(final TenantSlug slug);

  Tenant getTenantByCompanyCode(final String companyCode);

  PageResult<Tenant> listTenants(final int page, final int size);
}