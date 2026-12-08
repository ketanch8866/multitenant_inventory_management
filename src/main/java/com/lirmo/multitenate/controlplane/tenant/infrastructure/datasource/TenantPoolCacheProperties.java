package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * How many connection pools this instance keeps and for how long. The budget is the most connections one instance holds
 * open to one database server over all its tenants. PostgreSQL accepts 100 connections unless told otherwise, and the
 * migrator and the provisioning worker need some too, so the default stays below that; raise it together with the
 * server's limit, shared among your instances. A prepare threshold of 0 turns server-side prepared statements off,
 * which a connection pooler such as PgBouncer in transaction mode needs.
 */
@Validated
@ConfigurationProperties(prefix = "app.tenant.pools")
public record TenantPoolCacheProperties(
    @DefaultValue("10m") Duration idleTimeout,
    @DefaultValue("80") @Min(1) int connectionBudgetPerShard,
    @DefaultValue("0") @Min(0) int prepareThreshold) {
}
