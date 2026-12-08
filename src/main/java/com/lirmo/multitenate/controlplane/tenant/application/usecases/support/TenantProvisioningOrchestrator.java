//package com.lirmo.multitenate.controlplane.tenant.application.usecases.support;
//
//
//import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
//import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantProvisioningException;
//import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
//import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
//import com.lirmo.multitenate.controlplane.tenant.domain.port.out.ShardRepository;
//import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantAdminBootstrapPort;
//import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantProvisioningPort;
//import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
//import com.lirmo.multitenate.shared.transaction.ControlPlaneTransactional;
//import lombok.RequiredArgsConstructor;
//import lombok.extern.slf4j.Slf4j;
//import org.springframework.stereotype.Component;
//
//@Component
//@RequiredArgsConstructor
//@Slf4j
//@ControlPlaneTransactional
//public class TenantProvisioningOrchestrator {
//
//  private final TenantRepository tenantRepository;
//  private final ShardRepository shardRepository;
//  private final TenantProvisioningPort provisioningPort;
//  private final TenantAdminBootstrapPort adminBootstrapPort;
//
//  public Tenant provision(final Tenant tenant) {
//    try {
//
//      final Shard shard = this.shardRepository.findById(tenant.getShardId())
//          .orElseThrow(() -> TenantDomainException.shardNotFound(tenant.getShardId()));
//
//      this.provisioningPort.createDatabase(tenant.getDbName(), shard);
//      this.provisioningPort.migrateSchema(tenant.getId(), tenant.getDbName(), shard);
//      this.adminBootstrapPort.bootstrapAdminUser(
//          tenant.getId(), tenant.getDbName(),
//          tenant.getAdminUsername(), tenant.getAdminEmail(), tenant.getAdminFullName(),
//          tenant.getAdminPasswordHash()
//      );
//
//      this.shardRepository.save(shard.incrementTenantCount());
//
//      final Tenant activated = tenant.markActiveAfterProvisioning();
//      final Tenant saved = this.tenantRepository.save(activated);
//      log.info("Tenant provisioned - tenantId: {}, dbName: {}, shard: {}",
//          saved.getId(), saved.getDbName(), shard.getShardKey());
//      return saved;
//
//    } catch (final Exception e) {
//      log.error("Provisioning failed - tenantId: {}, dbName: {}", tenant.getId(), tenant.getDbName(), e);
//      this.tenantRepository.save(tenant.markFailed(e.getMessage()));
//      throw new TenantProvisioningException(
//          "Failed to provision tenant '%s': %s".formatted(tenant.getId(), e.getMessage()), e);
//    }
//  }
//}