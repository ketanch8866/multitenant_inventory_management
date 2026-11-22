package com.lirmo.multitenate.controlplane.tenant.domain.port.out;

/**
 * Holds the open connections of tenants; dropping a tenant's makes the next request connect afresh.
 */
public interface TenantConnectionCache {

  void evict(String tenantId);
}
