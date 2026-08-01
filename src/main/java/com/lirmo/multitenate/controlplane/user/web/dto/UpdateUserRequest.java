package com.lirmo.multitenate.controlplane.user.web.dto;

import com.lirmo.multitenate.controlplane.user.domain.model.UserRole;
import jakarta.validation.constraints.*;

import java.util.Set;

public record UpdateUserRequest(
    @NotBlank @Email @Size(max = 255) String email,
    @NotBlank @Size(max = 150) String firstName,
    @NotBlank @Size(max = 150) String lastName,
    @NotEmpty Set<UserRole> roles
) {
}
