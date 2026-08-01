package com.lirmo.multitenate.controlplane.tenant.web.dto;

import jakarta.validation.constraints.*;

public record UpdateTenantRequest(
    @NotBlank @Size(max = 200) String companyName,
    @NotBlank @Email String email
) {
}