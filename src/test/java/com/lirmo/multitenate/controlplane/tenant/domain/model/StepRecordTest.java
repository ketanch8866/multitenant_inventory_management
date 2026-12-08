package com.lirmo.multitenate.controlplane.tenant.domain.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StepRecordTest {

  private static final Instant START = Instant.parse("2026-11-20T10:00:00Z");
  private static final Instant END = Instant.parse("2026-11-20T10:00:05Z");

  @Test
  void aStepThatWorkedHasNoError() {
    final StepRecord record = StepRecord.ok(ProvisioningStep.MIGRATE_SCHEMA, 2, START, END);

    assertEquals(StepRecord.Outcome.OK, record.outcome());
    assertEquals("", record.error());
    assertEquals(2, record.attempt());
    assertEquals(ProvisioningStep.MIGRATE_SCHEMA, record.step());
  }

  @Test
  void aStepThatFailedKeepsItsError() {
    final StepRecord record = StepRecord.failed(ProvisioningStep.SEED_ADMIN, 1, START, END, "no space left");

    assertEquals(StepRecord.Outcome.FAILED, record.outcome());
    assertEquals("no space left", record.error());
  }

  @Test
  void attemptsAreCountedFromOne() {
    assertThrows(IllegalArgumentException.class, () -> StepRecord.ok(ProvisioningStep.SEED_ADMIN, 0, START, END));
  }

  @Test
  void everythingElseIsRequired() {
    assertThrows(NullPointerException.class, () -> StepRecord.ok(null, 1, START, END));
    assertThrows(NullPointerException.class, () -> StepRecord.ok(ProvisioningStep.SEED_ADMIN, 1, null, END));
    assertThrows(NullPointerException.class, () -> StepRecord.ok(ProvisioningStep.SEED_ADMIN, 1, START, null));
    assertThrows(NullPointerException.class, () -> StepRecord.failed(ProvisioningStep.SEED_ADMIN, 1, START, END, null));
  }
}
