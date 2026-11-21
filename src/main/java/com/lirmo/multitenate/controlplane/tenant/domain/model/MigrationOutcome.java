package com.lirmo.multitenate.controlplane.tenant.domain.model;

import java.util.Objects;

public sealed interface MigrationOutcome {

  /** The tenant database is now at {@code version} (which is also the answer when it already was). */
  record Migrated(SchemaVersion version) implements MigrationOutcome {
    public Migrated {
      Objects.requireNonNull(version, "version");
    }
  }

  /** Another instance is migrating this tenant database right now, so this one left it alone. */
  record LockedByAnotherInstance() implements MigrationOutcome {
  }
}
