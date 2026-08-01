package com.lirmo.multitenate.controlplane.tenant.domain.model;


import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import lombok.Getter;

import java.util.Objects;
import java.util.regex.Pattern;

@Getter
public final class TenantSlug {

  private static final Pattern VALID = Pattern.compile("^[a-z0-9]+(-[a-z0-9]+)*$");
  private static final int MIN_LENGTH = 3;
  private static final int MAX_LENGTH = 55;

  private final String value;

  private TenantSlug(final String value) {
    this.value = Objects.requireNonNull(value, "slug required");
    if (this.value.length() < MIN_LENGTH || this.value.length() > MAX_LENGTH || !VALID.matcher(this.value).matches()) {
      throw TenantDomainException.invalidSlug(this.value);
    }
  }

  public static TenantSlug ofRaw(final String value) {
    return new TenantSlug(value);
  }

  /** Derives a URL/DB-safe slug from a free-text company name. */
  public static TenantSlug generateFrom(final String companyName) {
    final String normalized = Objects.requireNonNull(companyName, "companyName required")
        .trim()
        .toLowerCase()
        .replaceAll("[^a-z0-9]+", "-")
        .replaceAll("^-+|-+$", "");
    return new TenantSlug(normalized);
  }

  @Override public boolean equals(final Object o) {
    return o instanceof TenantSlug s && value.equals(s.value);
  }
  @Override public int hashCode() { return value.hashCode(); }
  @Override public String toString() { return value; }
}