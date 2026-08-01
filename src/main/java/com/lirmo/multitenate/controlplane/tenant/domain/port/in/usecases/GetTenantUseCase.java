package com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases;

import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.shared.models.PageResult;


public interface GetTenantUseCase {
  Tenant getTenant(String tenantId);
  PageResult<Tenant> listTenants(int page, int size);
}