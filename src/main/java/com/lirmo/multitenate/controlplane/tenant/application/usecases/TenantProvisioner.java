package com.lirmo.multitenate.controlplane.tenant.application.usecases;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.*;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.ProvisionTenantsUseCase;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/**
 * Runs the steps of provisioning one tenant at a time, outside any transaction, and writes down after each step what
 * happened. Nothing wraps the steps, so a failure is on record whatever happens next, and a worker that dies is
 * replaced by another that carries on from the recorded step.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TenantProvisioner implements ProvisionTenantsUseCase {

  private static final int MAX_CAUSES = 5;

  private final TenantProvisioningQueue queue;
  private final TenantRepository tenants;
  private final ShardRepository shards;
  private final TenantProvisioningPort provisioning;
  private final TenantAdminBootstrapPort adminBootstrap;
  private final ProvisioningPolicy policy;
  private final Clock clock;

  private static String describe(final Throwable error) {
    final StringBuilder text = new StringBuilder(label(error));
    Throwable cause = error.getCause();
    for (int depth = 0; cause != null && depth < MAX_CAUSES; depth++) {
      text.append(" <- ").append(label(cause));
      cause = cause.getCause();
    }
    return text.toString();
  }

  private static String label(final Throwable error) {
    return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
  }

  @Override
  public boolean provisionNext(final String owner) {
    final Optional<String> claimed = this.queue.claimNext(owner, this.clock.instant(), this.policy.lease());
    claimed.ifPresent(tenantId -> runClaimed(owner, tenantId));
    return claimed.isPresent();
  }

  private void runClaimed(final String owner, final String tenantId) {
    Optional<Tenant> current = beingProvisioned(tenantId);
    while (current.isPresent() && runStep(owner, current.get())) {
      current = beingProvisioned(tenantId);
    }
  }

  private Optional<Tenant> beingProvisioned(final String tenantId) {
    return this.tenants.findById(tenantId).filter(tenant -> tenant.getStatus() == TenantStatus.PROVISIONING);
  }

  /**
   * Runs one step and records it. True while the tenant has another step for this worker to run.
   */
  private boolean runStep(final String owner, final Tenant tenant) {
    final StepResult result = attempt(tenant, tenant.stepToRun(), tenant.getProvisioningAttempts() + 1);
    if (!this.queue.save(owner, tenant, result.after(), result.record())) {
      log.warn("Provisioning of tenant {} stopped: this worker no longer holds its lease", tenant.getId());
      return false;
    }
    return result.after().getStatus() == TenantStatus.PROVISIONING;
  }

  private StepResult attempt(final Tenant tenant, final ProvisioningStep step, final int attempt) {
    final Instant started = this.clock.instant();
    try {
      execute(step, tenant);
      final Instant finished = this.clock.instant();
      return new StepResult(tenant.completeStep(step, finished), StepRecord.ok(step, attempt, started, finished));
    } catch (final RuntimeException e) {
      log.error("Provisioning step failed - tenantId: {}, step: {}, attempt: {}", tenant.getId(), step, attempt, e);
      final Instant finished = this.clock.instant();
      final Tenant failed = tenant.fail(step, describe(e), finished);
      return new StepResult(failed, StepRecord.failed(step, attempt, started, finished, failed.getProvisioningError()));
    }
  }

  private void execute(final ProvisioningStep step, final Tenant tenant) {
    final Shard shard = this.shards.findById(tenant.getShardId())
        .orElseThrow(() -> TenantDomainException.shardNotFound(tenant.getShardId()));
    switch (step) {
      case CREATE_DATABASE ->
          this.provisioning.createDatabase(tenant.getDbName(), shard);
      case MIGRATE_SCHEMA ->
          this.provisioning.migrateSchema(tenant.getId(), tenant.getDbName(), shard);
      case SEED_ADMIN -> this.adminBootstrap.bootstrapAdminUser(
          tenant.getId(), tenant.getDbName(), tenant.getAdminUsername(), tenant.getAdminEmail(),
          tenant.getAdminFullName(), tenant.getAdminPasswordHash());
    }
  }

  private record StepResult(Tenant after, StepRecord record) {
  }
}
