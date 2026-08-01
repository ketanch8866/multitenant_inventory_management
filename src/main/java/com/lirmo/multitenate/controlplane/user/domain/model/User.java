package com.lirmo.multitenate.controlplane.user.domain.model;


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
public final class User {

  private final String id;

  private final String tenantId;

  private final String email;

  private final String username;

  private final String password;

  @Builder.Default
  private final Set<UserRole> roles = Set.of();

  private final String firstName;

  private final String lastName;

  private final Instant createdAt;

  private final String createdBy;

  private final Instant updatedAt;

  private final String updatedBy;

  private final Long version;

  private final Boolean deleted;

  public String getFullName() {
    return firstName + " " + lastName;
  }

  public boolean hasRole(final UserRole role) {
    return this.roles.contains(role);
  }


  public boolean isCompanyAdmin() {
    return hasRole(UserRole.ROLE_COMPANY_ADMIN);
  }

  public boolean isAdministrator() {
    return hasRole(UserRole.ROLE_ADMINISTRATOR);
  }

  public boolean isUser() {
    return hasRole(UserRole.ROLE_USER);
  }

  public boolean isSalesOperator() {
    return hasRole(UserRole.ROLE_SALES_OPERATOR);
  }

  public void validate() {
    Objects.requireNonNull(email);
    Objects.requireNonNull(username);
    Objects.requireNonNull(password);
    if (this.roles == null || this.roles.isEmpty()) {
      throw new IllegalStateException("A user must have at least one role");
    }
  }
}
