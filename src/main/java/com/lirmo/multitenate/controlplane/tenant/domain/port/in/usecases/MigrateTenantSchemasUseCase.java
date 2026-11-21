package com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases;

import com.lirmo.multitenate.controlplane.tenant.domain.model.MigrationOutcome;
import com.lirmo.multitenate.controlplane.tenant.domain.model.MigrationReport;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantMigrationTarget;

public interface MigrateTenantSchemasUseCase {

  /** One run over every active tenant that is behind, on the calling thread. Returns at once if a run is in progress. */
  MigrationReport migratePending();

  /** Starts a run on its own thread. False if one is already in progress. */
  boolean startInBackground();

  /** Brings one tenant database up to date and records the result. Failures propagate to the caller. */
  MigrationOutcome migrateOne(String tenantId, TenantMigrationTarget target);
}
