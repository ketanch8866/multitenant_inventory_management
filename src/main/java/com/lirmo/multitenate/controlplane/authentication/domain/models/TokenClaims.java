package com.lirmo.multitenate.controlplane.authentication.domain.models;

import java.util.Set;

public record TokenClaims(
    String userId,
    String tenantId,
    Set<String> roles,
    PrincipalType principalType
) {
  public TokenClaims {
    roles = roles == null ? Set.of() : Set.copyOf(roles);
  }
  public enum PrincipalType { TENANT_USER, PLATFORM_USER }
}
