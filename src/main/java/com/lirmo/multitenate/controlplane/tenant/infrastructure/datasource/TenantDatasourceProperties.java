package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.tenant.datasource")
public record TenantDatasourceProperties(
    @NotBlank String host,
    @Min(1) int port,
    @NotBlank String adminUsername,
    @NotBlank String adminPassword,
    @NotBlank String driverClassName,
    @Min(1) int maxPoolSizePerTenant
) {
}