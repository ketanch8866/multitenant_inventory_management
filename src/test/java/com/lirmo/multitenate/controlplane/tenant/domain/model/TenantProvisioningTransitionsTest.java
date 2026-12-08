package com.lirmo.multitenate.controlplane.tenant.domain.model;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import com.lirmo.multitenate.testsupport.TenantObjects;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TenantProvisioningTransitionsTest {

  private static final Instant NOW = Instant.parse("2026-11-20T10:00:00Z");

  private static Tenant provisioning() {
    return TenantObjects.provisioning("t1", "s1").toBuilder()
        .provisioningLeaseOwner("worker-a")
        .provisioningLeaseUntil(NOW.plusSeconds(300))
        .build();
  }

  private static Tenant failedAtMigration() {
    return provisioning().fail(ProvisioningStep.CREATE_DATABASE, "x", NOW)
        .toBuilder().provisioningStep(ProvisioningStep.MIGRATE_SCHEMA).build();
  }

  @Test
  void aTenantWithNoRecordedStepStartsAtTheFirst() {
    final Tenant legacy = provisioning().toBuilder().provisioningStep(null).build();

    assertEquals(ProvisioningStep.CREATE_DATABASE, legacy.stepToRun());
  }

  @Test
  void completingAStepMovesOnToTheNextAndKeepsTheLease() {
    final Tenant next = provisioning().completeStep(ProvisioningStep.CREATE_DATABASE, NOW);

    assertEquals(TenantStatus.PROVISIONING, next.getStatus());
    assertEquals(ProvisioningStep.MIGRATE_SCHEMA, next.getProvisioningStep());
    assertEquals("worker-a", next.getProvisioningLeaseOwner());
    assertEquals("hash", next.getAdminPasswordHash());
    assertEquals(NOW, next.getUpdatedAt());
  }

  @Test
  void completingTheLastStepActivatesTheTenantAndForgetsTheAdminHash() {
    final Tenant atLastStep = provisioning().toBuilder().provisioningStep(ProvisioningStep.SEED_ADMIN).build();

    final Tenant active = atLastStep.completeStep(ProvisioningStep.SEED_ADMIN, NOW);

    assertEquals(TenantStatus.ACTIVE, active.getStatus());
    assertNull(active.getProvisioningStep());
    assertNull(active.getAdminPasswordHash());
    assertNull(active.getProvisioningError());
    assertNull(active.getProvisioningLeaseOwner());
    assertNull(active.getProvisioningLeaseUntil());
    assertEquals(NOW, active.getActivatedAt());
  }

  @Test
  void completingAStepThatIsNotNextIsRefused() {
    assertThrows(TenantDomainException.class, () -> provisioning().completeStep(ProvisioningStep.SEED_ADMIN, NOW));
  }

  @Test
  void onlyATenantBeingProvisionedCanCompleteAStep() {
    assertThrows(TenantDomainException.class,
        () -> failedAtMigration().completeStep(ProvisioningStep.MIGRATE_SCHEMA, NOW));
  }

  @Test
  void failingRecordsTheStepTheAttemptAndTheReasonAndReleasesTheLease() {
    final Tenant failed = provisioning().fail(ProvisioningStep.MIGRATE_SCHEMA, "flyway timed out", NOW);

    assertEquals(TenantStatus.FAILED, failed.getStatus());
    assertEquals(ProvisioningStep.MIGRATE_SCHEMA, failed.getProvisioningStep());
    assertEquals(1, failed.getProvisioningAttempts());
    assertEquals(NOW, failed.getLastProvisioningAttemptAt());
    assertEquals("flyway timed out", failed.getProvisioningError());
    assertNull(failed.getProvisioningLeaseOwner());
    assertNull(failed.getProvisioningLeaseUntil());
    assertEquals("hash", failed.getAdminPasswordHash());
  }

  @Test
  void aMissingReasonIsRecordedAsAnUnknownError() {
    assertEquals("unknown error", provisioning().fail(ProvisioningStep.CREATE_DATABASE, null, NOW).getProvisioningError());
    assertEquals("unknown error", provisioning().fail(ProvisioningStep.CREATE_DATABASE, "  ", NOW).getProvisioningError());
  }

  @Test
  void aVeryLongReasonIsCutToTheStoredLength() {
    final Tenant failed = provisioning().fail(ProvisioningStep.CREATE_DATABASE, "x".repeat(5000), NOW);

    assertEquals(1000, failed.getProvisioningError().length());
  }

  @Test
  void onlyATenantBeingProvisionedCanFail() {
    assertThrows(TenantDomainException.class, () -> failedAtMigration().fail(ProvisioningStep.MIGRATE_SCHEMA, "x", NOW));
  }

  @Test
  void retryingPutsAFailedTenantBackAndKeepsTheStepThatFailed() {
    final Tenant retried = failedAtMigration().retryProvisioning("ops", NOW.plusSeconds(60));

    assertEquals(TenantStatus.PROVISIONING, retried.getStatus());
    assertEquals(ProvisioningStep.MIGRATE_SCHEMA, retried.getProvisioningStep());
    assertNull(retried.getProvisioningError());
    assertNull(retried.getProvisioningLeaseOwner());
    assertEquals("ops", retried.getUpdatedBy());
    assertEquals(NOW.plusSeconds(60), retried.getUpdatedAt());
  }

  @Test
  void retryingIsRefusedAfterFiveFailedAttempts() {
    final Tenant exhausted = failedAtMigration().toBuilder().provisioningAttempts(5).build();

    assertThrows(TenantDomainException.class, () -> exhausted.retryProvisioning("ops", NOW.plusSeconds(3600)));
  }

  @Test
  void retryingIsRefusedDuringTheCooldownAndSaysHowLongToWait() {
    final TenantDomainException tooSoon = assertThrows(TenantDomainException.class,
        () -> failedAtMigration().retryProvisioning("ops", NOW.plusSeconds(10)));

    assertTrue(tooSoon.getMessage().contains("21"), tooSoon.getMessage());
  }

  @Test
  void retryingIsAllowedAsSoonAsTheCooldownHasPassed() {
    assertDoesNotThrow(() -> failedAtMigration().retryProvisioning("ops", NOW.plusSeconds(30)));
  }

  @Test
  void onlyAFailedTenantCanBeRetried() {
    assertThrows(TenantDomainException.class, () -> provisioning().retryProvisioning("ops", NOW.plusSeconds(60)));
  }

  @Test
  void aTenantBeingProvisionedNeedsTheAdminHashToBeValid() {
    final Tenant noHash = provisioning().toBuilder().adminPasswordHash(null).build();

    assertThrows(NullPointerException.class, noHash::validate);
  }

  @Test
  void anActiveTenantNeedsNoAdminHash() {
    final Tenant active = provisioning().toBuilder().status(TenantStatus.ACTIVE).adminPasswordHash(null).build();

    assertDoesNotThrow(active::validate);
  }
}
