package com.lirmo.multitenate.controlplane.authentication.domain.models;

/**
 * Who a refresh token belongs to: a tenant user (always scoped to a tenant) or a platform operator (never).
 */
public sealed interface RefreshPrincipal {

  private static void requireText(final String value, final String name) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
  }

  String id();

  /**
   * Tenant and platform sessions never mix, so every operation on a token states which kind it expects.
   */
  TokenClaims.PrincipalType type();

  record OfTenantUser(String id, String tenantId) implements RefreshPrincipal {
    public OfTenantUser {
      requireText(id, "id");
      requireText(tenantId, "tenantId");
    }

    @Override
    public TokenClaims.PrincipalType type() {
      return TokenClaims.PrincipalType.TENANT_USER;
    }
  }

  record OfPlatformUser(String id) implements RefreshPrincipal {
    public OfPlatformUser {
      requireText(id, "id");
    }

    @Override
    public TokenClaims.PrincipalType type() {
      return TokenClaims.PrincipalType.PLATFORM_USER;
    }
  }
}
