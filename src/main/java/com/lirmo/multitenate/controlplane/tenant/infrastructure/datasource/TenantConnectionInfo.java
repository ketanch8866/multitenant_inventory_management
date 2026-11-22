package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantDbCredentials;

public record TenantConnectionInfo(String host, int port, DbName dbName,
                                   TenantDbCredentials credentials) {
}
