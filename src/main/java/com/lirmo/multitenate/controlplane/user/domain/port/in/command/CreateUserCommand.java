package com.lirmo.multitenate.controlplane.user.domain.port.in.command;


import com.lirmo.multitenate.controlplane.user.domain.model.UserRole;

import java.util.Set;

public record CreateUserCommand(
    String tenantId,
    String username,
    String email,
    String rawPassword,
    String firstName,
    String lastName,
    Set<UserRole> roles,
    String createdBy
) {
}
