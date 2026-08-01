package com.lirmo.multitenate.controlplane.user.web.dto;


import com.lirmo.multitenate.controlplane.user.domain.model.UserRole;
import jakarta.validation.constraints.*;

import java.util.Set;

public record CreateUserRequest(

    @NotBlank @Size(min = 3, max = 50)
    String username,

    @NotBlank @Email @Size(max = 255)
    String email,

    @NotBlank @Size(min = 8, max = 100)
    String password,

    @NotBlank @Size(max = 150)
    String firstName,

    @NotBlank @Size(max = 150)
    String lastName,

    @NotEmpty
    Set<UserRole> roles
) {
}
