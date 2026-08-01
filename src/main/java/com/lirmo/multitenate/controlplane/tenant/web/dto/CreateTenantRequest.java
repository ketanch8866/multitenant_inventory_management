package com.lirmo.multitenate.controlplane.tenant.web.dto;


import jakarta.validation.constraints.*;

public record CreateTenantRequest(
    @NotBlank @Size(max = 200) String companyName,
    @NotBlank @Size(max = 50) String companyCode,
    @NotBlank @Email String email,
    @NotBlank @Size(min = 3, max = 50) String adminUsername,
    @NotBlank @Email String adminEmail,
    @NotBlank @Size(max = 150) String adminFullName,
    @NotBlank @Size(min = 8, max = 100) String adminPassword
) {
}