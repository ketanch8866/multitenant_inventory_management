package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;

public record TenantConnectionInfo(String host, int port, DbName dbName) {
}