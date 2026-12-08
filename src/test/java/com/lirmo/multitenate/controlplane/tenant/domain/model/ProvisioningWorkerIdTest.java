package com.lirmo.multitenate.controlplane.tenant.domain.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProvisioningWorkerIdTest {

  @Test
  void keepsItsValue() {
    assertEquals("host-1", new ProvisioningWorkerId("host-1").value());
  }

  @Test
  void aBlankIdIsRefused() {
    assertThrows(IllegalArgumentException.class, () -> new ProvisioningWorkerId(" "));
  }

  @Test
  void anIdLongerThanTheColumnIsRefused() {
    assertEquals(100, new ProvisioningWorkerId("x".repeat(100)).value().length());
    assertThrows(IllegalArgumentException.class, () -> new ProvisioningWorkerId("x".repeat(101)));
  }
}
