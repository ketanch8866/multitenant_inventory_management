package com.lirmo.multitenate.controlplane.tenant.domain.port.out;

import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;

public interface TenantProvisioningPort {
  void createDatabase(DbName dbName, Shard shard);

  void migrateSchema(String tenantId, DbName dbName, Shard shard);
}