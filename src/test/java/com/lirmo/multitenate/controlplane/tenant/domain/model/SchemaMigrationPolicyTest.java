package com.lirmo.multitenate.controlplane.tenant.domain.model;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SchemaMigrationPolicyTest {

  private final SchemaMigrationPolicy policy =
      new SchemaMigrationPolicy(4, Duration.ofSeconds(30), Duration.ofMinutes(10), Duration.ofSeconds(30));

  @Test
  void noFailuresMeansNoWait() {
    assertEquals(Duration.ZERO, this.policy.backoffAfter(0));
  }

  @Test
  void theFirstFailureWaitsTheBase() {
    assertEquals(Duration.ofSeconds(30), this.policy.backoffAfter(1));
  }

  @Test
  void eachFurtherFailureDoublesTheWait() {
    assertEquals(Duration.ofSeconds(60), this.policy.backoffAfter(2));
    assertEquals(Duration.ofSeconds(120), this.policy.backoffAfter(3));
    assertEquals(Duration.ofSeconds(240), this.policy.backoffAfter(4));
  }

  @Test
  void theWaitNeverExceedsTheMaximum() {
    assertEquals(Duration.ofMinutes(10), this.policy.backoffAfter(6));
    assertEquals(Duration.ofMinutes(10), this.policy.backoffAfter(500));
  }

  @Test
  void rejectsSettingsThatCouldNotWork() {
    final Duration thirty = Duration.ofSeconds(30);
    assertThrows(IllegalArgumentException.class, () -> new SchemaMigrationPolicy(0, thirty, thirty, thirty));
    assertThrows(IllegalArgumentException.class, () -> new SchemaMigrationPolicy(1, Duration.ZERO, thirty, thirty));
    assertThrows(IllegalArgumentException.class, () -> new SchemaMigrationPolicy(1, thirty.negated(), thirty, thirty));
    assertThrows(IllegalArgumentException.class, () -> new SchemaMigrationPolicy(1, thirty, Duration.ofSeconds(29), thirty));
    assertThrows(IllegalArgumentException.class, () -> new SchemaMigrationPolicy(1, thirty, thirty, Duration.ZERO));
  }
}
