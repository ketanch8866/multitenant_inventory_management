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

  record OfTenantUser(String id, String tenantId) implements RefreshPrincipal {
    public OfTenantUser {
      requireText(id, "id");
      requireText(tenantId, "tenantId");
    }
  }

  record OfPlatformUser(String id) implements RefreshPrincipal {
    public OfPlatformUser {
      requireText(id, "id");
    }
  }
}