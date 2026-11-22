package com.lirmo.multitenate.controlplane.tenant.domain.model;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RotationPolicyTest {

  @Test
  void keepsTheAgeAndTheBatchSizeItWasGiven() {
    final RotationPolicy policy = new RotationPolicy(Duration.ofDays(90), 20);

    assertEquals(Duration.ofDays(90), policy.maxAge());
    assertEquals(20, policy.batchSize());
  }

  @Test
  void aMaximumAgeOfZeroIsAllowedBecauseItRotatesEverything() {
    assertDoesNotThrow(() -> new RotationPolicy(Duration.ZERO, 1));
  }

  @Test
  void refusesANegativeAge() {
    assertThrows(IllegalArgumentException.class, () -> new RotationPolicy(Duration.ofSeconds(-1), 20));
  }

  @Test
  void refusesABatchOfNoTenants() {
    assertThrows(IllegalArgumentException.class, () -> new RotationPolicy(Duration.ofDays(90), 0));
  }

  @Test
  void refusesAMissingAge() {
    assertThrows(NullPointerException.class, () -> new RotationPolicy(null, 20));
  }
}
