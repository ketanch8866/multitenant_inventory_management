package com.lirmo.multitenate.controlplane.tenant.domain.model;

/** NOT_STARTED is derived (no row yet); only MIGRATED and FAILED are stored. */
public enum SchemaMigrationStatus {
  NOT_STARTED,
  MIGRATED,
  FAILED
}
