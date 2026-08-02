package com.lirmo.multitenate.controlplane.authentication.web.dto;


import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
    @NotBlank String companyCode,
    @NotBlank String username,
    @NotBlank String password
) {
}
