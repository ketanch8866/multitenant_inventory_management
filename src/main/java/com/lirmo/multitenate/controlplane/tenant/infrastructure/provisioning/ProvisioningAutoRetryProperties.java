package com.lirmo.multitenate.controlplane.tenant.infrastructure.provisioning;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Retrying a tenant whose provisioning failed, without anyone pressing the button. Every step is safe to run again, so
 * the worry is only wasting attempts on something that will not heal: the tenant's own limit still applies on top of
 * {@code maxAttempts}, and what is left after the automatic ones stays for a person. Off by default.
 */
@ConfigurationProperties(prefix = "app.tenant.provisioning.auto-retry")
public record ProvisioningAutoRetryProperties(
    @DefaultValue("false") boolean enabled,
    @DefaultValue("3") int maxAttempts,
    @DefaultValue("PT1M") Duration baseBackoff,
    @DefaultValue("10") int batch,
    @DefaultValue("PT1M") Duration initialDelay,
    @DefaultValue("PT30S") Duration interval) {

  public ProvisioningAutoRetryProperties {
    if (maxAttempts < 1) {
      throw new IllegalArgumentException("app.tenant.provisioning.auto-retry.max-attempts must be at least 1, got " + maxAttempts);
    }
    if (baseBackoff == null || baseBackoff.toSeconds() < 1) {
      throw new IllegalArgumentException("app.tenant.provisioning.auto-retry.base-backoff must be at least one second");
    }
    if (batch < 1) {
      throw new IllegalArgumentException("app.tenant.provisioning.auto-retry.batch must be at least 1, got " + batch);
    }
    if (initialDelay == null || initialDelay.isNegative()) {
      throw new IllegalArgumentException("app.tenant.provisioning.auto-retry.initial-delay must not be negative");
    }
    if (interval == null || interval.isZero() || interval.isNegative()) {
      throw new IllegalArgumentException("app.tenant.provisioning.auto-retry.interval must be positive");
    }
  }
}
