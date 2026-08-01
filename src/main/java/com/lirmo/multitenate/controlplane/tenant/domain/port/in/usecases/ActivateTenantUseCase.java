package com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases;

import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;

public interface ActivateTenantUseCase {
  Tenant activateTenant(String tenantId, String updatedBy);
}