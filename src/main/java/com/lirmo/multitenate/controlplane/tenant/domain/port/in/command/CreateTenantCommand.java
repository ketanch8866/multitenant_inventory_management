package com.lirmo.multitenate.controlplane.tenant.domain.port.in.command;

public record CreateTenantCommand(
    String companyName,
    String companyCode,
    String email,
    String adminUsername,
    String adminEmail,
    String adminFullName,
    String adminRawPassword,
    String createdBy
) {
}