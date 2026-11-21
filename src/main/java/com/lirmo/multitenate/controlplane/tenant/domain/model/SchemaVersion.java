package com.lirmo.multitenate.controlplane.tenant.domain.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * A Flyway-style version such as {@code 2} or {@code 1.4}. Parts compare as numbers, so 10 comes after 9, and
 * trailing zeros do not matter, so 1.0 equals 1.
 */
public record SchemaVersion(List<Long> parts) implements Comparable<SchemaVersion> {

  private static final Pattern VALID = Pattern.compile("^\\d{1,18}(\\.\\d{1,18})*$");

  public SchemaVersion {
    if (parts == null || parts.isEmpty()) {
      throw new IllegalArgumentException("A schema version needs at least one part");
    }
    final List<Long> trimmed = new ArrayList<>(parts);
    while (trimmed.size() > 1 && trimmed.get(trimmed.size() - 1) == 0L) {
      trimmed.remove(trimmed.size() - 1);
    }
    parts = List.copyOf(trimmed);
  }

  public static SchemaVersion of(final String value) {
    if (value == null || !VALID.matcher(value).matches()) {
      throw new IllegalArgumentException("Not a schema version: " + value);
    }
    return new SchemaVersion(Arrays.stream(value.split("\\.")).map(Long::parseLong).toList());
  }

  @Override
  public int compareTo(final SchemaVersion other) {
    final int length = Math.max(this.parts.size(), other.parts.size());
    for (int index = 0; index < length; index++) {
      final int byPart = Long.compare(partAt(index), other.partAt(index));
      if (byPart != 0) {
        return byPart;
      }
    }
    return 0;
  }

  @Override
  public String toString() {
    return this.parts.stream().map(String::valueOf).collect(Collectors.joining("."));
  }

  private long partAt(final int index) {
    return index < this.parts.size() ? this.parts.get(index) : 0L;
  }
}
