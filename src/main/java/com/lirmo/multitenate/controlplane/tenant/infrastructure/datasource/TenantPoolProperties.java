package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The request path's settings for tenant connection pools. Deliberately holds no credentials of any kind.
 */
@Validated
@ConfigurationProperties(prefix = "app.tenant.datasource")
public record TenantPoolProperties(
    @NotBlank String driverClassName,
    @Min(1) int maxPoolSizePerTenant
) {
}
