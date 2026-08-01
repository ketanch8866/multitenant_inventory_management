package com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases;

import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.command.UpdateTenantCommand;

public interface UpdateTenantUseCase {
  Tenant updateTenant(UpdateTenantCommand command);
}