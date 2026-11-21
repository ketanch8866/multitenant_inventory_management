package com.lirmo.multitenate.controlplane.tenant.domain.model;

import java.util.Locale;
import java.util.regex.Pattern;

/** The PostgreSQL role of one tenant: "t_" and the tenant's UUID without hyphens. Safe to put in SQL as an identifier. */
public record TenantRoleName(String value) {

  private static final Pattern COMPACT_UUID = Pattern.compile("^[0-9a-f]{32}$");
  private static final Pattern VALID = Pattern.compile("^t_[0-9a-f]{32}$");

  public TenantRoleName {
    if (value == null || !VALID.matcher(value).matches()) {
      throw new IllegalArgumentException("Not a tenant role name");
    }
  }

  public static TenantRoleName forTenant(final String tenantId) {
    final String compact = tenantId == null ? "" : tenantId.replace("-", "").toLowerCase(Locale.ROOT);
    if (!COMPACT_UUID.matcher(compact).matches()) {
      throw new IllegalArgumentException("A tenant role is derived from a UUID tenant id");
    }
    return new TenantRoleName("t_" + compact);
  }

  public String quoted() {
    return "\"" + this.value + "\"";
  }
}
