package com.lirmo.multitenate.controlplane.tenant.application.usecases;

import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantLookupHelper;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.ProvisioningStep;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantStatus;
import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
import com.lirmo.multitenate.testsupport.InMemoryTenantTable;
import com.lirmo.multitenate.testsupport.MutableClock;
import com.lirmo.multitenate.testsupport.TenantObjects;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RetryProvisioningServiceTest {

  private static final Instant FAILED_AT = Instant.parse("2026-11-20T10:00:00Z");

  private final MutableClock clock = new MutableClock(FAILED_AT.plus(Duration.ofMinutes(1)));
  private final InMemoryTenantTable table = new InMemoryTenantTable();
  private final RetryProvisioningService service =
      new RetryProvisioningService(new TenantLookupHelper(this.table), this.table, this.clock);

  private Tenant failedTenant() {
    return TenantObjects.provisioning("t1", "s1").fail(ProvisioningStep.MIGRATE_SCHEMA, "boom", FAILED_AT);
  }

  @Test
  void putsAFailedTenantBackInTheQueueAtTheStepThatFailed() {
    this.table.add(failedTenant());

    final Tenant retried = this.service.retryProvisioning("t1", "ops");

    assertEquals(TenantStatus.PROVISIONING, retried.getStatus());
    assertEquals(ProvisioningStep.MIGRATE_SCHEMA, retried.getProvisioningStep());
    assertEquals(TenantStatus.PROVISIONING, this.table.get("t1").getStatus());
  }

  @Test
  void anUnknownTenantIsNotFound() {
    assertThrows(ResourceNotFoundException.class, () -> this.service.retryProvisioning("nobody", "ops"));
  }

  @Test
  void aDeletedTenantIsNotFound() {
    this.table.add(failedTenant().toBuilder().deleted(true).build());

    assertThrows(ResourceNotFoundException.class, () -> this.service.retryProvisioning("t1", "ops"));
  }

  @Test
  void retryingTooSoonAfterTheLastAttemptIsRefused() {
    this.table.add(failedTenant());
    this.clock.advance(Duration.ofSeconds(-45));

    assertThrows(TenantDomainException.class, () -> this.service.retryProvisioning("t1", "ops"));
  }

  @Test
  void retryingAfterTooManyFailedAttemptsIsRefused() {
    this.table.add(failedTenant().toBuilder().provisioningAttempts(5).build());

    assertThrows(TenantDomainException.class, () -> this.service.retryProvisioning("t1", "ops"));
  }

  @Test
  void aTenantThatHasNotFailedCannotBeRetried() {
    this.table.add(TenantObjects.provisioning("t1", "s1"));

    assertThrows(TenantDomainException.class, () -> this.service.retryProvisioning("t1", "ops"));
  }

  @Test
  void twoRetriesAtOnceAreReportedAsSuchInsteadOfLeakingTheLockError() {
    this.table.add(failedTenant());
    this.table.failNextSaveWith(new OptimisticLockingFailureException("stale"));

    final TenantDomainException conflict =
        assertThrows(TenantDomainException.class, () -> this.service.retryProvisioning("t1", "ops"));

    assertTrue(conflict.getMessage().contains("already being retried"), conflict.getMessage());
  }
}
