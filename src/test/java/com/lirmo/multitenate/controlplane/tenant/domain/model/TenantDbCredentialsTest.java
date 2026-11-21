package com.lirmo.multitenate.controlplane.tenant.domain.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class TenantDbCredentialsTest {

  @Test
  void thePasswordNeverAppearsWhenTheCredentialsArePrinted() {
    final TenantDbCredentials credentials = new TenantDbCredentials("t_abc", "super-secret-password-value");

    assertFalse(credentials.toString().contains("super-secret"));
    assertEquals("TenantDbCredentials[user=t_abc, password=***]", credentials.toString());
  }
}
