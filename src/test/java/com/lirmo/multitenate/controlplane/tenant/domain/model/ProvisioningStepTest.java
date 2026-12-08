package com.lirmo.multitenate.controlplane.tenant.domain.model;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProvisioningStepTest {

  @Test
  void theStepsRunInThisOrder() {
    assertEquals(List.of(ProvisioningStep.CREATE_DATABASE, ProvisioningStep.MIGRATE_SCHEMA, ProvisioningStep.SEED_ADMIN),
        List.of(ProvisioningStep.values()));
  }

  @Test
  void provisioningStartsWithTheDatabase() {
    assertEquals(ProvisioningStep.CREATE_DATABASE, ProvisioningStep.first());
  }

  @Test
  void eachStepKnowsTheOneAfterIt() {
    assertEquals(Optional.of(ProvisioningStep.MIGRATE_SCHEMA), ProvisioningStep.CREATE_DATABASE.next());
    assertEquals(Optional.of(ProvisioningStep.SEED_ADMIN), ProvisioningStep.MIGRATE_SCHEMA.next());
  }

  @Test
  void theLastStepHasNoNext() {
    assertEquals(Optional.empty(), ProvisioningStep.SEED_ADMIN.next());
  }
}
