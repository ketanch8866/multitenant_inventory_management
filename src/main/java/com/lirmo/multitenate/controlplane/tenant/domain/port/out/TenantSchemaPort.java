package com.lirmo.multitenate.controlplane.tenant.domain.port.out;

import com.lirmo.multitenate.controlplane.tenant.domain.model.MigrationOutcome;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantMigrationTarget;

public interface TenantSchemaPort {

  /** Migrates one tenant database to the latest schema, or reports that another instance is already doing it. */
  MigrationOutcome migrate(TenantMigrationTarget target);
}
