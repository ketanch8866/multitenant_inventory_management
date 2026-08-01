package com.lirmo.multitenate.controlplane.authentication.web.dto;

import java.util.Set;

public record PlatformUserSummary(
    String id,
    String username,
    String fullName,
    Set<String> roles
) {
}