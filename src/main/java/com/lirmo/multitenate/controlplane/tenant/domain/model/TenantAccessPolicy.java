package com.lirmo.multitenate.controlplane.tenant.domain.model;

import java.time.Duration;

/** How far a tenant's role is allowed to go: how many connections, and how long a statement, a lock wait or an idle transaction may last. */
public record TenantAccessPolicy(
    int connectionLimit, Duration statementTimeout, Duration lockTimeout, Duration idleInTransactionTimeout) {

  public TenantAccessPolicy {
    if (connectionLimit < 1) {
      throw new IllegalArgumentException("connectionLimit must be at least 1");
    }
    requireWholeSeconds(statementTimeout, "statementTimeout");
    requireWholeSeconds(lockTimeout, "lockTimeout");
    requireWholeSeconds(idleInTransactionTimeout, "idleInTransactionTimeout");
  }

  private static void requireWholeSeconds(final Duration value, final String name) {
    if (value == null || value.isZero() || value.isNegative() || value.toMillis() % 1_000 != 0) {
      throw new IllegalArgumentException(name + " must be a positive whole number of seconds");
    }
  }
}
