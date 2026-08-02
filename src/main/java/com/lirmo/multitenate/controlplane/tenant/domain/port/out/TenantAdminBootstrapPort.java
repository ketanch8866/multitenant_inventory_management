package com.lirmo.multitenate.controlplane.tenant.domain.port.out;

import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;

public interface TenantAdminBootstrapPort {
  void bootstrapAdminUser(String tenantId, DbName dbName, String username, String email,
                          String fullName, String passwordHash);
}