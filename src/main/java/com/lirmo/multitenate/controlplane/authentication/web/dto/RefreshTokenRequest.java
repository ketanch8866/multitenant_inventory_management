package com.lirmo.multitenate.controlplane.authentication.web.dto;


import jakarta.validation.constraints.NotBlank;

public record RefreshTokenRequest(
    @NotBlank String refreshToken
) {
}
