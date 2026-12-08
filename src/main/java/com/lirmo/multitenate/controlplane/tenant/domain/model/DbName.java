package com.lirmo.multitenate.controlplane.tenant.domain.model;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;

import java.util.Objects;
import java.util.regex.Pattern;

@lombok.Getter
public final class DbName {

  private static final String PREFIX = "tenant_";
  private static final Pattern VALID = Pattern.compile("^tenant_[a-z0-9_]{1,55}$");
  private static final Pattern OPAQUE = Pattern.compile("^tenant_[0-9a-f]{32}$");

  private final String value;

  private DbName(final String value) {
    this.value = Objects.requireNonNull(value, "DbName required");
    if (!VALID.matcher(this.value).matches()) {
      throw TenantDomainException.invalidDbName(this.value);
    }
  }

  /**
   * The database of a tenant is named after a random key, never after the company, so no name or script can break it.
   */
  public static DbName fromKey(final String key) {
    return new DbName(PREFIX + key);
  }

  public static DbName ofRaw(final String value) {
    return new DbName(value);
  }

  /**
   * True for the name the provisioning worker gives: a random key and nothing else.
   */
  public boolean isOpaque() {
    return OPAQUE.matcher(this.value).matches();
  }

  @Override
  public boolean equals(final Object o) {
    return o instanceof DbName d && value.equals(d.value);
  }

  @Override
  public int hashCode() {
    return value.hashCode();
  }

  @Override
  public String toString() {
    return value;
  }
}
