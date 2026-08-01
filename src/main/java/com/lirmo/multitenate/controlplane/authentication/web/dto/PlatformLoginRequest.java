package com.lirmo.multitenate.controlplane.authentication.web.dto;

import jakarta.validation.constraints.NotBlank;

public record PlatformLoginRequest(@NotBlank String username,
                                     @NotBlank String password) {
}
