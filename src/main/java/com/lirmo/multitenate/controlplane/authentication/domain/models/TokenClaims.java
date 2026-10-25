package com.lirmo.multitenate.controlplane.authentication.domain.models;

import java.util.Set;

public record TokenClaims(
    String userId,
    String tenantId,
    Set<String> roles,
    PrincipalType principalType,
    TokenType tokenType,
    String tokenId
) {
  public TokenClaims {
    roles = roles == null ? Set.of() : Set.copyOf(roles);
  }

  public enum PrincipalType {
    TENANT_USER("multitenate-tenant-api"),
    PLATFORM_USER("multitenate-platform-api");

    private final String audience;

    PrincipalType(final String audience) {
      this.audience = audience;
    }

    /**
     * The only audience a token for this principal type may carry.
     */
    public String audience() {
      return this.audience;
    }
  }
}