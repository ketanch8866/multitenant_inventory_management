package com.lirmo.multitenate.controlplane.tenant.domain.model;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import com.lirmo.multitenate.testsupport.TenantObjects;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TenantAbandonTest {

  private static final Instant NOW = Instant.parse("2026-11-20T10:00:00Z");
  private static final String OPAQUE = "tenant_" + "a".repeat(32);

  private static Tenant failed() {
    return TenantObjects.provisioning("t1", "s1").toBuilder().dbName(DbName.ofRaw(OPAQUE)).build()
        .fail(ProvisioningStep.MIGRATE_SCHEMA, "boom", NOW);
  }

  @Test
  void aFailedTenantThatWasNeverActiveCanBeAbandoned() {
    final Tenant abandoned = failed().abandonProvisioning("ops", NOW.plusSeconds(60));

    assertEquals(Boolean.TRUE, abandoned.getDeleted());
    assertEquals(TenantStatus.FAILED, abandoned.getStatus());
    assertNull(abandoned.getAdminPasswordHash());
    assertEquals("ops", abandoned.getUpdatedBy());
    assertEquals(NOW.plusSeconds(60), abandoned.getUpdatedAt());
  }

  @Test
  void onlyATenantWhoseProvisioningFailedQualifies() {
    for (final TenantStatus status : new TenantStatus[] {
        TenantStatus.PROVISIONING, TenantStatus.ACTIVE, TenantStatus.SUSPENDED, TenantStatus.INACTIVE}) {
      final Tenant tenant = failed().toBuilder().status(status).build();

      final TenantDomainException refused =
          assertThrows(TenantDomainException.class, () -> tenant.abandonProvisioning("ops", NOW), status.name());

      assertTrue(refused.getMessage().contains("has not failed"), refused.getMessage());
    }
  }

  @Test
  void aTenantThatWasActiveOnceNeverQualifiesBecauseItsDataMayMatter() {
    final Tenant wasActive = failed().toBuilder().activatedAt(NOW.minusSeconds(3600)).build();

    final TenantDomainException refused =
        assertThrows(TenantDomainException.class, () -> wasActive.abandonProvisioning("ops", NOW));

    assertTrue(refused.getMessage().contains("active once"), refused.getMessage());
  }

  @Test
  void aDatabaseTheWorkerDidNotCreateIsLeftForSomeoneToRemoveByHand() {
    final Tenant legacy = failed().toBuilder().dbName(DbName.ofRaw("tenant_acme_trading")).build();

    final TenantDomainException refused =
        assertThrows(TenantDomainException.class, () -> legacy.abandonProvisioning("ops", NOW));

    assertTrue(refused.getMessage().contains("by hand"), refused.getMessage());
  }
}
