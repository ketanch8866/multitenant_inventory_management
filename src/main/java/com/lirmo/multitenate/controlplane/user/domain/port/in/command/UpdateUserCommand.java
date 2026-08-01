package com.lirmo.multitenate.controlplane.user.domain.port.in.command;


import com.lirmo.multitenate.controlplane.user.domain.model.UserRole;

import java.util.Set;

public record UpdateUserCommand(
    String tenantId,
    String userId,
    String email,
    String firstName,
    String lastName,
    Set<UserRole> roles,
    String updatedBy
) {
}