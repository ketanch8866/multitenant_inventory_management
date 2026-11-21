package com.lirmo.multitenate.controlplane.tenant.web.dto;

import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaStatusReport;

import java.time.Instant;
import java.util.List;

public record SchemaStatusResponse(
    String requiredVersion, int tenants, int current, int behind, int failed, List<Failure> failures) {

  public record Failure(String tenantId, int attempts, String lastError, Instant lastAttemptAt) {
  }

  public static SchemaStatusResponse from(final SchemaStatusReport report) {
    return new SchemaStatusResponse(
        report.required().toString(), report.tenants(), report.current(), report.behind(), report.failed(),
        report.failures().stream()
            .map(failure -> new Failure(
                failure.tenantId(), failure.attempts(), failure.lastError(), failure.lastAttemptAt()))
            .toList());
  }
}
