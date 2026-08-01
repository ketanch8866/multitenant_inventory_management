package com.lirmo.multitenate.controlplane.platformuser.web.dto;

import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformRole;
import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;

import java.time.Instant;
import java.util.Set;
import java.util.stream.Collectors;

public record PlatformUserResponse(
    String id,

    String username,
    String email,
    String firstName,
    String lastName,
    String fullName,
    Set<String> roles,
    Instant createdAt,
    Instant updatedAt) {
  public static PlatformUserResponse from(final PlatformUser user) {
    return new PlatformUserResponse(
        user.getId(),
        user.getUsername(),
        user.getEmail(),
        user.getFirstName(),
        user.getLastName(),
        user.getFullName(),
        user.getRoles().stream().map(PlatformRole::name).collect(Collectors.toSet()),
        user.getCreatedAt(),
        user.getUpdatedAt());
  }
}