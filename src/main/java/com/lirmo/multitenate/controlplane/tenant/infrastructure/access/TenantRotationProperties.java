package com.lirmo.multitenate.controlplane.tenant.infrastructure.access;

import com.lirmo.multitenate.controlplane.tenant.domain.model.RotationPolicy;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Off by default: until a password change reaches every instance's pools, rotate by hand and restart the others.
 */
@Validated
@ConfigurationProperties(prefix = "app.tenant.access.rotation")
public record TenantRotationProperties(
    @DefaultValue("false") boolean enabled,
    @DefaultValue("90d") Duration maxAge,
    @DefaultValue("20") @Min(1) int batchSize) {

  public RotationPolicy policy() {
    return new RotationPolicy(this.maxAge, this.batchSize);
  }
}
