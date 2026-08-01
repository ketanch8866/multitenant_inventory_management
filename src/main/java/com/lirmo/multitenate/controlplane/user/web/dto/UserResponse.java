package com.lirmo.multitenate.controlplane.user.web.dto;

import com.lirmo.multitenate.controlplane.user.domain.model.User;
import com.lirmo.multitenate.controlplane.user.domain.model.UserRole;

import java.time.Instant;
import java.util.Set;
import java.util.stream.Collectors;

public record UserResponse(
    String id,
    String tenantId,
    String username,
    String email,
    String firstName,
    String lastName,
    String fullName,
    Set<String> roles,
    Instant createdAt,
    Instant updatedAt
) {
  public static UserResponse from(final User user) {
    return new UserResponse(
        user.getId(),
        user.getTenantId(),
        user.getUsername(),
        user.getEmail(),
        user.getFirstName(),
        user.getLastName(),
        user.getFullName(),
        user.getRoles().stream().map(UserRole::name).collect(Collectors.toSet()),
        user.getCreatedAt(),
        user.getUpdatedAt()
    );
  }
}
