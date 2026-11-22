package com.lirmo.multitenate.controlplane.tenant.application.usecases.support;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantSchemaOutdatedException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaMigrationPolicy;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantDbCredentials;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * The one door to a tenant's database for a request. A tenant gets connections only when its schema is current, it has
 * a database role of its own, and no password rotation is half done; otherwise the request is told to come back. What
 * comes out is the tenant's own role: the admin account is never an option here.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TenantConnectionAdmission {

  private final TenantSchemaGate schemaGate;
  private final TenantCredentialVault vault;
  private final SchemaMigrationPolicy policy;

  public TenantDbCredentials admit(final String tenantId) {
    this.schemaGate.requireCurrent(tenantId);
    if (this.vault.rotationPending(tenantId)) {
      log.warn("Request blocked, a password rotation is unfinished - tenantId: {}", tenantId);
      throw new TenantSchemaOutdatedException(this.policy.retryAfter());
    }
    return this.vault.find(tenantId).orElseThrow(() -> {
      log.warn("Request blocked, the tenant has no database role yet - tenantId: {}", tenantId);
      return new TenantSchemaOutdatedException(this.policy.retryAfter());
    });
  }
}
