package com.lirmo.multitenate.controlplane.tenant.domain.model;


import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import lombok.Getter;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

@Getter
public final class TenantSlug {

  private static final Pattern VALID = Pattern.compile("^[a-z0-9]+(-[a-z0-9]+)*$");
  private static final int MIN_LENGTH = 3;
  private static final int MAX_LENGTH = 55;
  private static final String FALLBACK_PREFIX = "tenant-";
  private static final int FALLBACK_KEY_LENGTH = 8;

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

  /**
   * A slug from the company name, or from the key when the name leaves nothing usable (a name written in another
   * script, say). A slug is for display and URLs only; nothing else is derived from it.
   */
  public static TenantSlug fromNameOrKey(final String companyName, final String key) {
    final String normalized = slugify(Objects.requireNonNull(companyName, "companyName required"));
    return normalized.length() >= MIN_LENGTH
        ? new TenantSlug(normalized)
        : new TenantSlug(FALLBACK_PREFIX + key.substring(0, FALLBACK_KEY_LENGTH));
  }

  private static String slugify(final String text) {
    final String dashed = text.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
    final String cut = dashed.length() > MAX_LENGTH ? dashed.substring(0, MAX_LENGTH) : dashed;
    return cut.replaceAll("-+$", "");
  }

  /**
   * The same slug made unique with a short suffix, shortened first if there is no room for it.
   */
  public TenantSlug withSuffix(final String suffix) {
    final int room = MAX_LENGTH - suffix.length() - 1;
    final String base = this.value.length() > room ? this.value.substring(0, room).replaceAll("-+$", "") : this.value;
    return new TenantSlug(base + "-" + suffix);
  }

  @Override
  public boolean equals(final Object o) {
    return o instanceof TenantSlug s && value.equals(s.value);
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
