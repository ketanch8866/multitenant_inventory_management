package com.lirmo.multitenate.controlplane.tenant.domain.model;

/**
 * What one scheduled rotation run did. A failed tenant is retried by the next run.
 */
public record RotationReport(int rotated, int failed) {
}
