package com.lirmo.multitenate.controlplane.tenant.infrastructure.provisioning;

import com.lirmo.multitenate.controlplane.tenant.domain.model.ProvisioningPolicy;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties(prefix = "app.tenant.provisioning")
public record TenantProvisioningProperties(
    @DefaultValue("true") boolean enabled,
    @DefaultValue("5m") Duration lease,
    @DefaultValue("10") @Min(1) int maxPerRun) {

  public ProvisioningPolicy policy() {
    return new ProvisioningPolicy(this.lease);
  }
}
