package com.lirmo.multitenate.controlplane.tenant.domain.model;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TenantAccessPolicyTest {

  private static final Duration S30 = Duration.ofSeconds(30);

  @Test
  void acceptsWholeSecondTimeoutsAndAtLeastOneConnection() {
    assertDoesNotThrow(() -> new TenantAccessPolicy(1, S30, S30, S30));
  }

  @Test
  void refusesSettingsThatCouldNotWork() {
    assertThrows(IllegalArgumentException.class, () -> new TenantAccessPolicy(0, S30, S30, S30));
    assertThrows(IllegalArgumentException.class, () -> new TenantAccessPolicy(5, Duration.ZERO, S30, S30));
    assertThrows(IllegalArgumentException.class, () -> new TenantAccessPolicy(5, S30, S30.negated(), S30));
    assertThrows(IllegalArgumentException.class, () -> new TenantAccessPolicy(5, S30, S30, Duration.ofMillis(1500)));
    assertThrows(IllegalArgumentException.class, () -> new TenantAccessPolicy(5, null, S30, S30));
  }
}
