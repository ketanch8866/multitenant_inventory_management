package com.lirmo.multitenate.controlplane.tenant.web.dto;

/** {@code started} is false when a run was already in progress. */
public record MigrationStartedResponse(boolean started) {
}
