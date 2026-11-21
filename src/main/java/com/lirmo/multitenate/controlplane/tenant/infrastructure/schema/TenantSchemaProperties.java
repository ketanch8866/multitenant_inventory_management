package com.lirmo.multitenate.controlplane.tenant.infrastructure.schema;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.List;

/**
 * {@code autoMigrate} says whether this instance runs the migrator by itself (at startup and every minute). Turn it
 * off on instances that should only serve traffic, and keep it on for the one that does the work.
 */
@Validated
@ConfigurationProperties(prefix = "app.tenant.schema")
public record TenantSchemaProperties(
    @DefaultValue("classpath:db/migration/tenant") @NotEmpty List<String> locations,
    @DefaultValue("true") boolean autoMigrate,
    @DefaultValue("4") @Min(1) @Max(32) int parallelism,
    @DefaultValue("30s") Duration baseBackoff,
    @DefaultValue("1h") Duration maxBackoff,
    @DefaultValue("30s") Duration retryAfter,
    @DefaultValue("10") @Min(1) int connectTimeoutSeconds) {
}
