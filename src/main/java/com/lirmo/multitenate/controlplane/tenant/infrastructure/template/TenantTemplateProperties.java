package com.lirmo.multitenate.controlplane.tenant.infrastructure.template;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;
import java.util.Locale;
import java.util.Set;

/**
 * Cloning new tenant databases from a ready-made copy of the tenant schema instead of replaying every migration. Off by
 * default: with {@code enabled} false nothing here runs, and a tenant database is created exactly as it always was.
 */
@ConfigurationProperties(prefix = "app.tenant.template")
public record TenantTemplateProperties(
    @DefaultValue("false") boolean enabled,
    @DefaultValue("2") int keep,
    @DefaultValue("") String strategy,
    @DefaultValue("PT20S") Duration initialDelay,
    @DefaultValue("PT10M") Duration checkInterval) {

  private static final Set<String> STRATEGIES = Set.of("", "WAL_LOG", "FILE_COPY");

  public TenantTemplateProperties {
    if (keep < 1) {
      throw new IllegalArgumentException("app.tenant.template.keep must be at least 1, got " + keep);
    }
    strategy = strategy == null ? "" : strategy.trim().toUpperCase(Locale.ROOT);
    if (!STRATEGIES.contains(strategy)) {
      throw new IllegalArgumentException(
          "app.tenant.template.strategy must be empty, WAL_LOG or FILE_COPY, got '%s'".formatted(strategy));
    }
    if (initialDelay == null || initialDelay.isNegative()) {
      throw new IllegalArgumentException("app.tenant.template.initial-delay must not be negative");
    }
    if (checkInterval == null || checkInterval.isZero() || checkInterval.isNegative()) {
      throw new IllegalArgumentException("app.tenant.template.check-interval must be positive");
    }
  }

  /** What follows the template name in CREATE DATABASE: nothing for the server's own default, else the strategy. */
  public String strategyClause() {
    return this.strategy.isEmpty() ? "" : " STRATEGY = " + this.strategy;
  }
}
