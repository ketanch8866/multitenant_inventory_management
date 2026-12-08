package com.lirmo.multitenate.controlplane.tenant.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * One provisioning step that ran: the row it leaves in the history. The error is empty when the step worked.
 */
public record StepRecord(
    ProvisioningStep step, int attempt, Instant startedAt, Instant finishedAt,
    Outcome outcome, String error) {

  public StepRecord {
    Objects.requireNonNull(step, "step");
    Objects.requireNonNull(startedAt, "startedAt");
    Objects.requireNonNull(finishedAt, "finishedAt");
    Objects.requireNonNull(outcome, "outcome");
    Objects.requireNonNull(error, "error");
    if (attempt < 1) {
      throw new IllegalArgumentException("Attempts are counted from 1");
    }
  }

  public static StepRecord ok(
      final ProvisioningStep step, final int attempt, final Instant startedAt, final Instant finishedAt) {
    return new StepRecord(step, attempt, startedAt, finishedAt, Outcome.OK, "");
  }

  public static StepRecord failed(
      final ProvisioningStep step, final int attempt, final Instant startedAt, final Instant finishedAt,
      final String error) {
    return new StepRecord(step, attempt, startedAt, finishedAt, Outcome.FAILED, error);
  }

  public enum Outcome {
    OK,
    FAILED
  }
}
