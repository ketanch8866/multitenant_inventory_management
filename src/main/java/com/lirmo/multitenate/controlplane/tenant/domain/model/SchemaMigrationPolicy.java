package com.lirmo.multitenate.controlplane.tenant.domain.model;

import java.time.Duration;

/**
 * How hard the migrator pushes: how many tenant databases at once, how long a failing tenant is left alone, and what
 * clients are told to wait while a tenant's database is behind.
 */
public record SchemaMigrationPolicy(int parallelism, Duration baseBackoff, Duration maxBackoff, Duration retryAfter) {

  public SchemaMigrationPolicy {
    if (parallelism < 1) {
      throw new IllegalArgumentException("parallelism must be at least 1");
    }
    requirePositive(baseBackoff, "baseBackoff");
    requirePositive(retryAfter, "retryAfter");
    if (maxBackoff == null || maxBackoff.compareTo(baseBackoff) < 0) {
      throw new IllegalArgumentException("maxBackoff must not be shorter than baseBackoff");
    }
  }

  /** The wait after {@code failedAttempts} failures in a row: the base, doubling each time, never beyond the maximum. */
  public Duration backoffAfter(final int failedAttempts) {
    if (failedAttempts < 1) {
      return Duration.ZERO;
    }
    Duration delay = this.baseBackoff;
    for (int attempt = 1; attempt < failedAttempts && delay.compareTo(this.maxBackoff) < 0; attempt++) {
      delay = delay.multipliedBy(2);
    }
    return delay.compareTo(this.maxBackoff) > 0 ? this.maxBackoff : delay;
  }

  private static void requirePositive(final Duration value, final String name) {
    if (value == null || value.isZero() || value.isNegative()) {
      throw new IllegalArgumentException(name + " must be a positive duration");
    }
  }
}
