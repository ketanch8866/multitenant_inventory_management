package com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases;

import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;

public interface RetryProvisioningUseCase {
  Tenant retryProvisioning(String tenantId, String updatedBy);
}