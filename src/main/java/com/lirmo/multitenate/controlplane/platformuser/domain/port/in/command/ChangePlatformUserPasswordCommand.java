package com.lirmo.multitenate.controlplane.platformuser.domain.port.in.command;

public record ChangePlatformUserPasswordCommand( String userId,
                                                 String currentRawPassword,
                                                 String newRawPassword,
                                                 String updatedBy,
                                                 boolean selfService) {
}
