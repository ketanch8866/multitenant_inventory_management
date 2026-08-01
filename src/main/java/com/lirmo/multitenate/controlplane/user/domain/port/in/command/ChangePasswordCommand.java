package com.lirmo.multitenate.controlplane.user.domain.port.in.command;

public record ChangePasswordCommand(
        String tenantId,
        String userId,
        String currentRawPassword,
        String newRawPassword,
        String updatedBy,
        boolean selfService) {
}
