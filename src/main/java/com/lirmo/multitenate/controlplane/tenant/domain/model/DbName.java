package com.lirmo.multitenate.controlplane.tenant.domain.model;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;

import java.util.Objects;
import java.util.regex.Pattern;

@lombok.Getter
public final class DbName {

  private static final String PREFIX = "tenant_";
  private static final Pattern VALID = Pattern.compile("^tenant_[a-z0-9_]{1,55}$");

  private final String value;

  private DbName(final String value) {
    this.value = Objects.requireNonNull(value, "DbName required");
    if (!VALID.matcher(this.value).matches()) {
      throw TenantDomainException.invalidDbName(this.value);
    }
  }

  public static DbName fromSlug(final TenantSlug slug) {
    return new DbName(PREFIX + slug.getValue().replace("-", "_"));
  }

  public static DbName ofRaw(final String value) {
    return new DbName(value);
  }

  @Override public boolean equals(final Object o) {
    return o instanceof DbName d && value.equals(d.value);
  }
  @Override public int hashCode() { return value.hashCode(); }
  @Override public String toString() { return value; }
}