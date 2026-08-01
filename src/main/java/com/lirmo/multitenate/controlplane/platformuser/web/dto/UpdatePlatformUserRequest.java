package com.lirmo.multitenate.controlplane.platformuser.web.dto;

import java.util.Set;

import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

public record UpdatePlatformUserRequest(@NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(max = 150) String firstName,
        @NotBlank @Size(max = 150) String lastName,
        @NotEmpty Set<PlatformRole> roles) {
}
