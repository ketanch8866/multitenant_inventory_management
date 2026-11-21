package com.lirmo.multitenate.controlplane.tenant.domain.port.out;

import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaVersion;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantSchemaCandidate;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface TenantSchemaStateRepository {

  /** Every active, non-deleted tenant with whatever schema state is recorded for it. */
  List<TenantSchemaCandidate> findActiveCandidates();

  Optional<SchemaVersion> findVersion(String tenantId);

  void recordMigrated(String tenantId, SchemaVersion version, Instant at);

  /** Keeps the last known version, counts the attempt and stores the error. */
  void recordFailed(String tenantId, String error, Instant at);
}
