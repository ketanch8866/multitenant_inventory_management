package com.lirmo.multitenate.controlplane.tenant.domain.model;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProvisioningPolicyTest {

  @Test
  void keepsTheLease() {
    assertEquals(Duration.ofMinutes(5), new ProvisioningPolicy(Duration.ofMinutes(5)).lease());
  }

  @Test
  void aLeaseOfNoTimeIsRefused() {
    assertThrows(IllegalArgumentException.class, () -> new ProvisioningPolicy(Duration.ZERO));
    assertThrows(IllegalArgumentException.class, () -> new ProvisioningPolicy(Duration.ofSeconds(-1)));
  }

  @Test
  void aMissingLeaseIsRefused() {
    assertThrows(NullPointerException.class, () -> new ProvisioningPolicy(null));
  }
}
