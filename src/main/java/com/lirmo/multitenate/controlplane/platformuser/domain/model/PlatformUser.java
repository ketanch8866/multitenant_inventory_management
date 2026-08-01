package com.lirmo.multitenate.controlplane.platformuser.domain.model;

import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;

@Getter
@Builder(toBuilder = true)
@EqualsAndHashCode(of = "id")
@ToString(exclude = "password")
public final class PlatformUser {

  private final String id;

  private final String username;

  private final String email;

  private final String password;

  @Builder.Default
  private final Set<PlatformRole> roles = Set.of();

  private final String firstName;

  private final String lastName;

  private final Instant createdAt;

  private final String createdBy;

  private final Instant updatedAt;

  private final String updatedBy;
  private final Long version;
  @Builder.Default
  private final boolean deleted = false;

  public String getFullName() {
    return firstName + " " + lastName;
  }
  public boolean hasRole(final PlatformRole role) {
    return this.roles.contains(role);
  }
  public boolean isPlatformAdmin() {
    return hasRole(PlatformRole.ROLE_PLATFORM_ADMIN);
  }

  public void validate() {

    Objects.requireNonNull(username, "username is required");
    Objects.requireNonNull(email, "email is required");
    Objects.requireNonNull(password, "password is required");
    Objects.requireNonNull(firstName, "firstName is required");
    Objects.requireNonNull(lastName, "lastName is required");

    if (this.roles == null || this.roles.isEmpty()) {
      throw new IllegalStateException("A user must have at least one role");
    }
  }
}