package com.lirmo.multitenate.controlplane.tenant.application.usecases;

import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantAbandonment;
import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantLookupHelper;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantSchemaOutdatedException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.RemovalOutcome;
import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaMigrationPolicy;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantAccessTarget;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantMigrationTarget;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.AbandonProvisioningUseCase;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.ShardRepository;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantDatabaseRemovalPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;

/**
 * Cleans up after a tenant whose provisioning failed for good. The database and role go first, because they are the
 * part that cannot be undone and the part that can fail; the master database is only changed once they are gone. If
 * that last part fails, the whole operation can simply be run again: removing what is already gone is not an error.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AbandonProvisioningService implements AbandonProvisioningUseCase {

  private final TenantLookupHelper lookupHelper;
  private final ShardRepository shards;
  private final TenantDatabaseRemovalPort removal;
  private final TenantAbandonment abandonment;
  private final SchemaMigrationPolicy policy;
  private final Clock clock;

  @Override
  public void abandonProvisioning(final String tenantId, final String requestedBy) {
    final Tenant tenant = this.lookupHelper.requireTenant(tenantId);
    final Tenant abandoned = tenant.abandonProvisioning(requestedBy, this.clock.instant());
    final Shard shard = this.shards.findById(tenant.getShardId())
        .orElseThrow(() -> TenantDomainException.shardNotFound(tenant.getShardId()));

    final RemovalOutcome outcome = this.removal.removeIfUnused(new TenantAccessTarget(tenantId,
        new TenantMigrationTarget(shard.getHost(), shard.getPort(), tenant.getDbName().getValue())));
    switch (outcome) {
      case RemovalOutcome.Removed removed -> this.abandonment.finish(abandoned);
      case RemovalOutcome.NotEmpty notEmpty -> throw TenantDomainException.databaseNotEmpty(tenantId, notEmpty.table());
      case RemovalOutcome.LockedByAnotherInstance locked -> throw new TenantSchemaOutdatedException(this.policy.retryAfter());
    }
    log.warn("Provisioning abandoned, database and role removed - tenantId: {}, by: {}", tenantId, requestedBy);
  }
}
