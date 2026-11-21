package com.lirmo.multitenate.controlplane.tenant.domain.model;

/** What one run did. {@code due} counts the tenants it set out to migrate. */
public record MigrationReport(boolean alreadyRunning, int due, int migrated, int failed, int skippedLocked) {

  public static MigrationReport inProgress() {
    return new MigrationReport(true, 0, 0, 0, 0);
  }

  /** Tenants a run was stopped before it reached; the next run picks them up. */
  public int notReached() {
    return this.due - this.migrated - this.failed - this.skippedLocked;
  }
}
