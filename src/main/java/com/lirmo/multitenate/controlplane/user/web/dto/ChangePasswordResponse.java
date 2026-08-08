package com.lirmo.multitenate.controlplane.user.web.dto;

import java.time.Instant;

public record ChangePasswordResponse(
    String userId,
    String message,
    Instant changedAt
) {
}
