package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

@FunctionalInterface
public interface PoolFactory {

  TenantPool create(String tenantId, TenantConnectionInfo info);
}
