package com.lirmo.multitenate.controlplane.platformuser.domain.port.in.command;

import java.util.Set;

import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformRole;

public record UpdatePlatformUserCommand(

        String userId,
        String email,
        String firstName,
        String lastName,
        Set<PlatformRole> roles,
        String updatedBy) {
}