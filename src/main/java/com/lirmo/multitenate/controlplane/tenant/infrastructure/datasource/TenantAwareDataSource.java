package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantConnectionAdmission;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantDbCredentials;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantStatus;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.ShardRepository;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
import com.lirmo.multitenate.configuration.tenantConfig.TenantContext;
import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
import com.lirmo.multitenate.shared.exception.ServiceUnavailableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.datasource.AbstractDataSource;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;

/**
 * The data source the tenant-scoped persistence uses: every connection comes from the pool of the tenant the current
 * request belongs to. It has no routing table of its own to keep in step; the pools live in {@link TenantPoolManager}.
 */
@Slf4j
@RequiredArgsConstructor
public class TenantAwareDataSource extends AbstractDataSource {

  private final TenantPoolManager pools;
  private final TenantRepository tenantRepository;
  private final ShardRepository shardRepository;
  private final TenantConnectionAdmission admission;

  @Override
  public Connection getConnection() throws SQLException {
    final String tenantId = requireTenantId();
    final TenantPool pool = poolOf(tenantId);
    try {
      return pool.getConnection();
    } catch (final SQLException e) {
      if (!pool.isClosed()) {
        throw e;
      }
      log.debug("The pool of tenant [{}] was closed under the request, using a fresh one", tenantId);
      return poolOf(tenantId).getConnection();
    }
  }

  @Override
  public Connection getConnection(final String username, final String password) throws SQLException {
    throw new SQLFeatureNotSupportedException("A tenant's connection always uses the tenant's own database role");
  }

  private static String requireTenantId() {
    final String tenantId = TenantContext.getCurrentTenant();
    if (tenantId == null) {
      throw new IllegalStateException(
          "No tenant context set. The tenant data source only serves tenant-scoped (data-plane) repositories, which "
              + "must run within a request that has already resolved a tenant. If this was reached during application "
              + "startup or a background job, that call path is missing a TenantContext.setCurrentTenant() step.");
    }
    return tenantId;
  }

  private TenantPool poolOf(final String tenantId) {
    try {
      return this.pools.pool(tenantId, () -> loadConnectionInfo(tenantId));
    } catch (final ResourceNotFoundException | TenantDomainException | ServiceUnavailableException e) {
      throw e;
    } catch (final RuntimeException e) {
      log.error("Failed to resolve data source for tenant [{}]", tenantId, e);
      throw new DataAccessResourceFailureException("Could not resolve database connection for tenant: " + tenantId, e);
    }
  }

  private TenantConnectionInfo loadConnectionInfo(final String tenantId) {
    final Tenant tenant = this.tenantRepository.findById(tenantId)
        .orElseThrow(() -> new ResourceNotFoundException("Tenant not found: " + tenantId));

    if (tenant.getStatus() != TenantStatus.ACTIVE) {
      log.warn("Blocked connection routing for non-active tenant - tenantId: {}, status: {}",
          tenantId, tenant.getStatus());
      throw TenantDomainException.invalidStateTransition(tenant.getStatus().name(), TenantStatus.ACTIVE.name());
    }

    final TenantDbCredentials credentials = this.admission.admit(tenantId);
    final Shard shard = this.shardRepository.findById(tenant.getShardId())
        .orElseThrow(() -> TenantDomainException.shardNotFound(tenant.getShardId()));

    log.info("Provisioning new pooled connection for tenant [{}] -> shard [{}] ({}:{}) -> db [{}]",
        tenantId, shard.getShardKey(), shard.getHost(), shard.getPort(), tenant.getDbName().getValue());
    return new TenantConnectionInfo(shard.getHost(), shard.getPort(), tenant.getDbName(), credentials);
  }
}
