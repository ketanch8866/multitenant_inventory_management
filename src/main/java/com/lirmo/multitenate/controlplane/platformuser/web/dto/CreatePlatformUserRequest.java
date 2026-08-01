package com.lirmo.multitenate.controlplane.platformuser.web.dto;

import java.util.Set;

import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformRole;
import com.lirmo.multitenate.controlplane.user.domain.model.UserRole;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

public record CreatePlatformUserRequest(@NotBlank @Size(min = 3, max = 50) String username,

        @NotBlank @Email @Size(max = 255) String email,

        @NotBlank @Size(min = 8, max = 100) String password,

        @NotBlank @Size(max = 150) String firstName,

        @NotBlank @Size(max = 150) String lastName,

        @NotEmpty Set<PlatformRole> roles) {
}
