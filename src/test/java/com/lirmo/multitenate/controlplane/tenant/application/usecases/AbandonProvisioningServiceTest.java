package com.lirmo.multitenate.controlplane.tenant.application.usecases;

import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantAbandonment;
import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantLookupHelper;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantSchemaOutdatedException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;
import com.lirmo.multitenate.controlplane.tenant.domain.model.ProvisioningStep;
import com.lirmo.multitenate.controlplane.tenant.domain.model.RemovalOutcome;
import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaMigrationPolicy;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.model.ShardStatus;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantAccessTarget;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantStatus;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantAbandonmentPort;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantDatabaseRemovalPort;
import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
import com.lirmo.multitenate.testsupport.InMemoryShards;
import com.lirmo.multitenate.testsupport.InMemoryTenantTable;
import com.lirmo.multitenate.testsupport.MutableClock;
import com.lirmo.multitenate.testsupport.TenantObjects;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AbandonProvisioningServiceTest {

  private static final String OPAQUE = "tenant_" + "a".repeat(32);
  private static final Instant FAILED_AT = Instant.parse("2026-11-20T10:00:00Z");
  private static final String REMOVE = "remove t1 db1:5433/" + OPAQUE;

  private final List<String> journal = new ArrayList<>();
  private final MutableClock clock = new MutableClock(FAILED_AT.plusSeconds(600));
  private final InMemoryTenantTable table = new InMemoryTenantTable();
  private final InMemoryShards shards = new InMemoryShards();
  private final ScriptedRemoval removal = new ScriptedRemoval(this.journal);
  private final RecordingAbandonment abandonment = new RecordingAbandonment(this.journal);
  private final SchemaMigrationPolicy policy =
      new SchemaMigrationPolicy(1, Duration.ofSeconds(30), Duration.ofHours(1), Duration.ofSeconds(45));
  private final AbandonProvisioningService service = new AbandonProvisioningService(
      new TenantLookupHelper(this.table), this.shards, this.removal,
      new TenantAbandonment(this.abandonment, this.table), this.policy, this.clock);

  AbandonProvisioningServiceTest() {
    this.shards.add(Shard.builder().id("s1").host("db1").port(5433).status(ShardStatus.ACTIVE).build());
  }

  private static Tenant failedTenant() {
    return TenantObjects.provisioning("t1", "s1").toBuilder().dbName(DbName.ofRaw(OPAQUE)).build()
        .fail(ProvisioningStep.MIGRATE_SCHEMA, "boom", FAILED_AT);
  }

  @Test
  void removesTheDatabaseAndRoleFirstThenForgetsTheTenant() {
    this.table.add(failedTenant());

    this.service.abandonProvisioning("t1", "ops");

    assertEquals(List.of(REMOVE, "forget t1 s1"), this.journal);
    final Tenant abandoned = this.table.get("t1");
    assertEquals(Boolean.TRUE, abandoned.getDeleted());
    assertEquals(TenantStatus.FAILED, abandoned.getStatus());
    assertEquals("ops", abandoned.getUpdatedBy());
    assertEquals(FAILED_AT.plusSeconds(600), abandoned.getUpdatedAt());
    assertEquals(null, abandoned.getAdminPasswordHash());
  }

  @Test
  void anUnknownTenantIsNotFound() {
    assertThrows(ResourceNotFoundException.class, () -> this.service.abandonProvisioning("nobody", "ops"));

    assertEquals(List.of(), this.journal);
  }

  @Test
  void aDeletedTenantIsNotFound() {
    this.table.add(failedTenant().toBuilder().deleted(true).build());

    assertThrows(ResourceNotFoundException.class, () -> this.service.abandonProvisioning("t1", "ops"));
  }

  @Test
  void aTenantStillBeingProvisionedIsRefusedAndNothingIsTouched() {
    this.table.add(TenantObjects.provisioning("t1", "s1").toBuilder().dbName(DbName.ofRaw(OPAQUE)).build());

    assertThrows(TenantDomainException.class, () -> this.service.abandonProvisioning("t1", "ops"));

    assertEquals(List.of(), this.journal);
  }

  @Test
  void anActiveTenantIsNeverAbandoned() {
    this.table.add(failedTenant().toBuilder().status(TenantStatus.ACTIVE).build());

    assertThrows(TenantDomainException.class, () -> this.service.abandonProvisioning("t1", "ops"));

    assertEquals(List.of(), this.journal);
  }

  @Test
  void aTenantThatWasActiveOnceIsRefusedAndNothingIsTouched() {
    this.table.add(failedTenant().toBuilder().activatedAt(FAILED_AT.minusSeconds(3600)).build());

    assertThrows(TenantDomainException.class, () -> this.service.abandonProvisioning("t1", "ops"));

    assertEquals(List.of(), this.journal);
  }

  @Test
  void aDatabaseTheWorkerDidNotCreateIsRefusedAndNothingIsTouched() {
    this.table.add(failedTenant().toBuilder().dbName(DbName.ofRaw("tenant_acme_trading")).build());

    assertThrows(TenantDomainException.class, () -> this.service.abandonProvisioning("t1", "ops"));

    assertEquals(List.of(), this.journal);
  }

  @Test
  void aDatabaseThatHoldsDataIsLeftInPlaceAndTheTenantIsKept() {
    this.table.add(failedTenant());
    this.removal.outcome = new RemovalOutcome.NotEmpty("products");

    final TenantDomainException refused =
        assertThrows(TenantDomainException.class, () -> this.service.abandonProvisioning("t1", "ops"));

    assertTrue(refused.getMessage().contains("products"), refused.getMessage());
    assertEquals(List.of(REMOVE), this.journal);
    assertEquals(Boolean.FALSE, this.table.get("t1").getDeleted());
  }

  @Test
  void aBusyDatabaseTellsTheClientWhenToComeBackAndNothingIsForgotten() {
    this.table.add(failedTenant());
    this.removal.outcome = new RemovalOutcome.LockedByAnotherInstance();

    final TenantSchemaOutdatedException busy =
        assertThrows(TenantSchemaOutdatedException.class, () -> this.service.abandonProvisioning("t1", "ops"));

    assertEquals(45, busy.getRetryAfterSeconds());
    assertEquals(List.of(REMOVE), this.journal);
  }

  @Test
  void aFailureRemovingTheDatabaseLeavesTheTenantAsItWas() {
    this.table.add(failedTenant());
    this.removal.failure = new IllegalStateException("the shard is down");

    assertThrows(IllegalStateException.class, () -> this.service.abandonProvisioning("t1", "ops"));

    assertEquals(List.of(REMOVE), this.journal);
    assertEquals(Boolean.FALSE, this.table.get("t1").getDeleted());
  }

  @Test
  void aFailureOnTheMasterSideCanSimplyBeRunAgain() {
    this.table.add(failedTenant());
    this.abandonment.failNext = new IllegalStateException("the master is busy");

    assertThrows(IllegalStateException.class, () -> this.service.abandonProvisioning("t1", "ops"));
    assertEquals(Boolean.FALSE, this.table.get("t1").getDeleted());

    this.service.abandonProvisioning("t1", "ops");

    assertEquals(List.of(REMOVE, "forget t1 s1", REMOVE, "forget t1 s1"), this.journal);
    assertEquals(Boolean.TRUE, this.table.get("t1").getDeleted());
  }

  @Test
  void aMissingShardStopsEverythingBeforeTheDatabaseIsTouched() {
    this.table.add(failedTenant().toBuilder().shardId("gone").build());

    assertThrows(TenantDomainException.class, () -> this.service.abandonProvisioning("t1", "ops"));

    assertEquals(List.of(), this.journal);
  }

  private static final class ScriptedRemoval implements TenantDatabaseRemovalPort {
    private final List<String> journal;
    private RemovalOutcome outcome = new RemovalOutcome.Removed();
    private RuntimeException failure;

    ScriptedRemoval(final List<String> journal) {
      this.journal = journal;
    }

    @Override
    public RemovalOutcome removeIfUnused(final TenantAccessTarget target) {
      this.journal.add("remove %s %s:%d/%s".formatted(target.tenantId(), target.database().host(),
          target.database().port(), target.database().dbName()));
      if (this.failure != null) {
        throw this.failure;
      }
      return this.outcome;
    }
  }

  private static final class RecordingAbandonment implements TenantAbandonmentPort {
    private final List<String> journal;
    private RuntimeException failNext;

    RecordingAbandonment(final List<String> journal) {
      this.journal = journal;
    }

    @Override
    public void forget(final String tenantId, final String shardId) {
      this.journal.add("forget " + tenantId + " " + shardId);
      if (this.failNext != null) {
        final RuntimeException error = this.failNext;
        this.failNext = null;
        throw error;
      }
    }
  }
}
