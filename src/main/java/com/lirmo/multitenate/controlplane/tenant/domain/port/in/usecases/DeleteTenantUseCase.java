package com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases;

public interface DeleteTenantUseCase {
  void deleteTenant(String tenantId, String deletedBy);
}