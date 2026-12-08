//package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;
//
//import com.lirmo.multitenate.configuration.tenantConfig.TenantContext;
//import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantConnectionAdmission;
//import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
//import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
//import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
//import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantDbCredentials;
//import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantStatus;
//import com.lirmo.multitenate.controlplane.tenant.domain.port.out.ShardRepository;
//import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
//import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
//import com.lirmo.multitenate.shared.exception.ServiceUnavailableException;
//import lombok.RequiredArgsConstructor;
//import lombok.extern.slf4j.Slf4j;
//import org.springframework.dao.DataAccessResourceFailureException;
//import org.springframework.jdbc.datasource.lookup.AbstractRoutingDataSource;
//
//import javax.sql.DataSource;
//import java.util.Map;
//
//
//@RequiredArgsConstructor
//@Slf4j
//public class TenantRoutingDataSource extends AbstractRoutingDataSource {
//
//  private final TenantDataSourceRegistry registry;
//  private final TenantRepository tenantRepository;
//  private final ShardRepository shardRepository;
//  private final TenantConnectionAdmission admission;
//
//  @Override
//  public void afterPropertiesSet() {
//
//  }
//
//  @Override
//  protected DataSource determineTargetDataSource() {
//    final String tenantId = TenantContext.getCurrentTenant();
//    if (tenantId == null) {
//      throw new IllegalStateException(
//          "No tenant context set. TenantRoutingDataSource only serves tenant-scoped " +
//              "(data-plane) repositories, which must run within a request that has already " +
//              "resolved a tenant. If this was reached during application startup or a " +
//              "background job, that call path is missing a TenantContext.setCurrentTenant() step.");
//    }
//
//    try {
//      return this.registry.resolve(tenantId, () -> loadConnectionInfo(tenantId));
//    } catch (final ResourceNotFoundException | TenantDomainException |
//                   ServiceUnavailableException ex) {
//      throw ex;
//    } catch (final Exception ex) {
//      log.error("Failed to resolve data source for tenant [{}]", tenantId, ex);
//      throw new DataAccessResourceFailureException(
//          "Could not resolve database connection for tenant: " + tenantId, ex);
//    }
//  }
//
//  private TenantConnectionInfo loadConnectionInfo(final String tenantId) {
//    final Tenant tenant = this.tenantRepository.findById(tenantId)
//        .orElseThrow(() -> new ResourceNotFoundException("Tenant not found: " + tenantId));
//
//    if (tenant.getStatus() != TenantStatus.ACTIVE) {
//      log.warn("Blocked connection routing for non-active tenant - tenantId: {}, status: {}",
//          tenantId, tenant.getStatus());
//      throw TenantDomainException.invalidStateTransition(tenant.getStatus().name(), TenantStatus.ACTIVE.name());
//    }
//
//    final TenantDbCredentials credentials = this.admission.admit(tenantId);
//
//    final Shard shard = this.shardRepository.findById(tenant.getShardId())
//        .orElseThrow(() -> TenantDomainException.shardNotFound(tenant.getShardId()));
//
//    log.info("Provisioning new pooled connection for tenant [{}] -> shard [{}] ({}:{}) -> db [{}]",
//        tenantId, shard.getShardKey(), shard.getHost(), shard.getPort(), tenant.getDbName().getValue());
//    return new TenantConnectionInfo(shard.getHost(), shard.getPort(), tenant.getDbName(), credentials);
//  }
//
//  @Override
//  protected Object determineCurrentLookupKey() {
//    return null; // dead code — determineTargetDataSource() is fully overridden above
//  }
//
//  @Override
//  public Map<Object, DataSource> getResolvedDataSources() {
//    return Map.of(); // dead code — same reason
//  }
//}
