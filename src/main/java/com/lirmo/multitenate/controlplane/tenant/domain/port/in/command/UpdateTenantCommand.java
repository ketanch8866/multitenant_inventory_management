package com.lirmo.multitenate.controlplane.tenant.domain.port.in.command;

public record UpdateTenantCommand(
    String tenantId,
    String companyName,
    String email,
    String updatedBy
) {
}