package com.lirmo.multitenate.controlplane.tenant.web.mapper;

import com.lirmo.multitenate.controlplane.tenant.domain.port.in.command.CreateTenantCommand;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.command.UpdateTenantCommand;
import com.lirmo.multitenate.controlplane.tenant.web.dto.CreateTenantRequest;
import com.lirmo.multitenate.controlplane.tenant.web.dto.UpdateTenantRequest;
import org.springframework.stereotype.Component;

@Component
public class TenantWebMapper {

  public CreateTenantCommand toCommand(final CreateTenantRequest request, final String createdBy) {
    return new CreateTenantCommand(
        request.companyName(), request.companyCode(), request.email(),
        request.adminUsername(), request.adminEmail(), request.adminFullName(),
        request.adminPassword(), createdBy
    );
  }

  public UpdateTenantCommand toCommand(final UpdateTenantRequest request, final String tenantId, final String updatedBy) {
    return new UpdateTenantCommand(tenantId, request.companyName(), request.email(), updatedBy);
  }
}