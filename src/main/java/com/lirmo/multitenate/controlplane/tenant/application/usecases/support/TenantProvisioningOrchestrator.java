package com.lirmo.multitenate.controlplane.tenant.application.usecases.support;


import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantProvisioningException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantAdminBootstrapPort;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantProvisioningPort;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Slf4j
@Transactional
public class TenantProvisioningOrchestrator {

  private final TenantRepository tenantRepository;
  private final TenantProvisioningPort provisioningPort;
  private final TenantAdminBootstrapPort adminBootstrapPort;

  public Tenant provision(final Tenant tenant) {
    try {
      this.provisioningPort.createDatabase(tenant.getDbName());
      this.provisioningPort.migrateSchema(tenant.getId(), tenant.getDbName());
      this.adminBootstrapPort.bootstrapAdminUser(
          tenant.getId(), tenant.getDbName(),
          tenant.getAdminUsername(), tenant.getAdminEmail(), tenant.getAdminFullName(),
          tenant.getAdminPasswordHash()
      );

      final Tenant activated = tenant.markActiveAfterProvisioning();
      final Tenant saved = this.tenantRepository.save(activated);
      log.info("Tenant provisioned - tenantId: {}, dbName: {}", saved.getId(), saved.getDbName());
      return saved;

    } catch (final Exception e) {
      log.error("Provisioning failed - tenantId: {}, dbName: {}", tenant.getId(), tenant.getDbName(), e);
      this.tenantRepository.save(tenant.markFailed(e.getMessage()));
      throw new TenantProvisioningException(
          "Failed to provision tenant '%s': %s".formatted(tenant.getId(), e.getMessage()), e);
    }
  }
}