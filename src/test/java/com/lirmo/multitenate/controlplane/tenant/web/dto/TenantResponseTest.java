package com.lirmo.multitenate.controlplane.tenant.web.dto;

import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantStatus;
import com.lirmo.multitenate.testsupport.TenantObjects;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TenantResponseTest {

  @Test
  void aTenantBeingProvisionedShowsItsStatusAndTheStepItWaitsFor() {
    final TenantResponse response = TenantResponse.from(TenantObjects.provisioning("t1", "s1"));

    assertEquals("PROVISIONING", response.status());
    assertEquals("CREATE_DATABASE", response.provisioningStep());
  }

  @Test
  void anActiveTenantHasNoStepLeft() {
    final Tenant active = TenantObjects.provisioning("t1", "s1").toBuilder()
        .status(TenantStatus.ACTIVE).provisioningStep(null).build();

    assertNull(TenantResponse.from(active).provisioningStep());
  }
}
