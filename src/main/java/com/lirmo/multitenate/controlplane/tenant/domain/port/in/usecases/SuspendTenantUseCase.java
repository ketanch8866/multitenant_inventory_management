package com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases;

import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;

public interface SuspendTenantUseCase {
  Tenant suspendTenant(String tenantId, String updatedBy);
}