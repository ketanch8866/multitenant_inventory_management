package com.lirmo.multitenate.controlplane.tenant.domain.port.out;

import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;

public interface TenantProvisioningPort {
  void createDatabase(DbName dbName);
  void migrateSchema(String tenantId, DbName dbName);
}