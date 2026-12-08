package com.lirmo.multitenate.controlplane.tenant.domain.port.out;

import com.lirmo.multitenate.controlplane.tenant.domain.model.StepRecord;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

public interface TenantProvisioningQueue {

  /**
   * Takes the oldest tenant that is waiting to be provisioned and has no live lease, and leases it to {@code owner}.
   * Instances claiming at the same moment never get the same tenant.
   */
  Optional<String> claimNext(String owner, Instant now, Duration lease);

  /**
   * Stores a change the lease holder made to the tenant, together with the history row for the step. Each call is its
   * own transaction: a failure is on record whatever the caller does next. False, and nothing stored, when the lease
   * is no longer the owner's or the tenant changed in the meantime.
   */
  boolean save(String owner, Tenant before, Tenant after, StepRecord record);
}
