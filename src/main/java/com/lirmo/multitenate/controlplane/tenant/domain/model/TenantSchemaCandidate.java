package com.lirmo.multitenate.controlplane.tenant.domain.model;

import java.time.Instant;

/**
 * An active tenant together with what is known about its schema. {@code version}, {@code lastError} and
 * {@code lastAttemptAt} are null while nothing has been recorded yet.
 */
public record TenantSchemaCandidate(
    String tenantId,
    TenantMigrationTarget target,
    SchemaVersion version,
    SchemaMigrationStatus status,
    int attempts,
    String lastError,
    Instant lastAttemptAt,
    boolean accessReady) {

  public boolean isBehind(final SchemaVersion required) {
    return this.version == null || this.version.compareTo(required) < 0;
  }

  /** Behind on the schema, or its database role has not been prepared yet. */
  public boolean needsWork(final SchemaVersion required) {
    return isBehind(required) || !this.accessReady;
  }

  /** A tenant that failed waits out its backoff; every other tenant is due straight away. */
  public boolean isDue(final Instant now, final SchemaMigrationPolicy policy) {
    if (this.status != SchemaMigrationStatus.FAILED || this.lastAttemptAt == null) {
      return true;
    }
    return !now.isBefore(this.lastAttemptAt.plus(policy.backoffAfter(this.attempts)));
  }
}
