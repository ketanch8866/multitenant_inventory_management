package com.lirmo.multitenate.controlplane.tenant.application.usecases;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantSchemaOutdatedException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.*;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.RotateTenantCredentialsUseCase;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.*;
import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
public class TenantCredentialRotator implements RotateTenantCredentialsUseCase {

  private static final String SCHEDULER = "system:credential-rotation";

  private final TenantRepository tenants;
  private final ShardRepository shards;
  private final TenantAccessPort access;
  private final TenantConnectionCache connections;
  private final TenantCredentialRepository credentials;
  private final SchemaMigrationPolicy schemaPolicy;
  private final RotationPolicy rotationPolicy;
  private final Clock clock;

  @Override
  public void rotate(final String tenantId, final String requestedBy) {
    final Tenant tenant = requireActive(tenantId);
    final Shard shard = this.shards.findById(tenant.getShardId())
        .orElseThrow(() -> TenantDomainException.shardNotFound(tenant.getShardId()));
    final TenantAccessTarget target = new TenantAccessTarget(tenantId,
        new TenantMigrationTarget(shard.getHost(), shard.getPort(), tenant.getDbName().getValue()));

    if (this.access.rotatePassword(target) instanceof AccessOutcome.LockedByAnotherInstance) {
      throw new TenantSchemaOutdatedException(this.schemaPolicy.retryAfter());
    }
    this.connections.evict(tenantId);
    log.warn("Tenant database password rotated - tenantId: {}, by: {}", tenantId, requestedBy);
  }

  @Override
  public RotationReport rotateDue() {
    final Instant cutoff = this.clock.instant().minus(this.rotationPolicy.maxAge());
    int rotated = 0;
    int failed = 0;
    for (final String tenantId : this.credentials.findTenantIdsDueForRotation(cutoff, this.rotationPolicy.batchSize())) {
      try {
        rotate(tenantId, SCHEDULER);
        rotated++;
      } catch (final RuntimeException e) {
        failed++;
        log.error("Scheduled rotation of a tenant database password failed - tenantId: {}", tenantId, e);
      }
    }
    return new RotationReport(rotated, failed);
  }

  private Tenant requireActive(final String tenantId) {
    final Tenant tenant = this.tenants.findById(tenantId)
        .filter(found -> !Boolean.TRUE.equals(found.getDeleted()))
        .orElseThrow(() -> new ResourceNotFoundException("Tenant not found: " + tenantId));
    if (tenant.getStatus() != TenantStatus.ACTIVE) {
      throw TenantDomainException.invalidStateTransition(tenant.getStatus().name(), TenantStatus.ACTIVE.name());
    }
    return tenant;
  }
}
