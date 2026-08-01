package com.lirmo.multitenate.controlplane.platformuser.domain.port.in.command;

import java.util.Set;

import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformRole;

public record CreatePlatformUserCommand(

        String username,
        String email,
        String rawPassword,
        String firstName,
        String lastName,
        Set<PlatformRole> roles,
        String createdBy) {

}
