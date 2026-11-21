package com.lirmo.multitenate.controlplane.tenant.domain.model;

import java.time.Instant;
import java.util.List;

public record SchemaStatusReport(
    SchemaVersion required, int tenants, int current, int behind, int failed, List<FailedTenant> failures) {

  public record FailedTenant(String tenantId, int attempts, String lastError, Instant lastAttemptAt) {
  }
}
