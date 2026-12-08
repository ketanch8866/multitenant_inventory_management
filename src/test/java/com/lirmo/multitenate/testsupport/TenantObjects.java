package com.lirmo.multitenate.testsupport;

import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;
import com.lirmo.multitenate.controlplane.tenant.domain.model.ProvisioningStep;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantSlug;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantStatus;

import java.time.Instant;

public final class TenantObjects {

  private TenantObjects() {
  }

  /** A tenant waiting to be provisioned, at the first step, on the given shard. Derive variants with toBuilder(). */
  public static Tenant provisioning(final String id, final String shardId) {
    return Tenant.builder()
        .id(id)
        .companyName("Acme")
        .companyCode("acme")
        .email("acme@acme.test")
        .slug(TenantSlug.ofRaw("acme-" + id))
        .dbName(DbName.ofRaw("tenant_" + id))
        .shardId(shardId)
        .status(TenantStatus.PROVISIONING)
        .provisioningStep(ProvisioningStep.CREATE_DATABASE)
        .adminUsername("admin")
        .adminEmail("admin@acme.test")
        .adminFullName("Ada Admin")
        .adminPasswordHash("hash")
        .createdAt(Instant.parse("2026-11-20T09:00:00Z"))
        .createdBy("ops")
        .deleted(false)
        .version(0L)
        .build();
  }
}
