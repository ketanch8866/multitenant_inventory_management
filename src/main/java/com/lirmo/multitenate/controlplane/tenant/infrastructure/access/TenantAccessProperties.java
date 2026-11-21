package com.lirmo.multitenate.controlplane.tenant.infrastructure.access;

import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantAccessPolicy;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties(prefix = "app.tenant.access")
public record TenantAccessProperties(
    @DefaultValue("30") @Min(1) int connectionLimit,
    @DefaultValue("30s") Duration statementTimeout,
    @DefaultValue("5s") Duration lockTimeout,
    @DefaultValue("60s") Duration idleInTransactionTimeout,
    @DefaultValue("10") @Min(1) int connectTimeoutSeconds) {

  public TenantAccessPolicy policy() {
    return new TenantAccessPolicy(
        this.connectionLimit, this.statementTimeout, this.lockTimeout, this.idleInTransactionTimeout);
  }
}
