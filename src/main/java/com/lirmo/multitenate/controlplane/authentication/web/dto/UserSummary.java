package com.lirmo.multitenate.controlplane.authentication.web.dto;

import java.util.Set;

public record UserSummary(
    String id,
    String tenantId,
    String username,
    String fullName,
    Set<String> roles
) {
}
