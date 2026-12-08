package com.lirmo.multitenate.controlplane.tenant.application.usecases;

import com.lirmo.multitenate.controlplane.tenant.domain.model.ProvisioningPolicy;
import com.lirmo.multitenate.controlplane.tenant.domain.model.ProvisioningStep;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.model.ShardStatus;
import com.lirmo.multitenate.controlplane.tenant.domain.model.StepRecord;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantStatus;
import com.lirmo.multitenate.testsupport.InMemoryShards;
import com.lirmo.multitenate.testsupport.InMemoryTenantTable;
import com.lirmo.multitenate.testsupport.MutableClock;
import com.lirmo.multitenate.testsupport.StubProvisioningSteps;
import com.lirmo.multitenate.testsupport.TenantObjects;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TenantProvisionerTest {

  private static final Duration LEASE = Duration.ofMinutes(5);
  private static final List<String> ALL_STEPS =
      List.of("createDatabase tenant_t1@db1", "migrateSchema t1", "seedAdmin t1 admin");

  private final MutableClock clock = new MutableClock(Instant.parse("2026-11-20T10:00:00Z"));
  private final InMemoryTenantTable table = new InMemoryTenantTable();
  private final InMemoryShards shards = new InMemoryShards();
  private final StubProvisioningSteps steps = new StubProvisioningSteps();
  private final TenantProvisioner provisioner = new TenantProvisioner(
      this.table, this.table, this.shards, this.steps, this.steps, new ProvisioningPolicy(LEASE), this.clock);

  TenantProvisionerTest() {
    this.shards.add(Shard.builder().id("s1").host("db1").port(5433).status(ShardStatus.ACTIVE).build());
  }

  @Test
  void runsEveryStepInOrderAndTheTenantEndsActive() {
    this.table.add(TenantObjects.provisioning("t1", "s1"));

    final boolean handled = this.provisioner.provisionNext("worker-a");

    assertTrue(handled);
    assertEquals(ALL_STEPS, this.steps.journal());
    final Tenant done = this.table.get("t1");
    assertEquals(TenantStatus.ACTIVE, done.getStatus());
    assertNull(done.getProvisioningStep());
    assertNull(done.getAdminPasswordHash());
    assertNull(done.getProvisioningLeaseOwner());
    assertEquals(Instant.parse("2026-11-20T10:00:00Z"), done.getActivatedAt());
    assertEquals(List.of(ProvisioningStep.CREATE_DATABASE, ProvisioningStep.MIGRATE_SCHEMA, ProvisioningStep.SEED_ADMIN),
        this.table.records().stream().map(StepRecord::step).toList());
    assertTrue(this.table.records().stream()
        .allMatch(record -> record.outcome() == StepRecord.Outcome.OK && record.attempt() == 1));
  }

  @Test
  void whenNothingIsWaitingNothingRuns() {
    assertFalse(this.provisioner.provisionNext("worker-a"));

    assertEquals(List.of(), this.steps.journal());
  }

  @Test
  void resumesAtTheRecordedStepInsteadOfStartingOver() {
    this.table.add(TenantObjects.provisioning("t1", "s1").toBuilder().provisioningStep(ProvisioningStep.MIGRATE_SCHEMA).build());

    this.provisioner.provisionNext("worker-a");

    assertEquals(List.of("migrateSchema t1", "seedAdmin t1 admin"), this.steps.journal());
    assertEquals(TenantStatus.ACTIVE, this.table.get("t1").getStatus());
  }

  @Test
  void aTenantFromBeforeStepsWereRecordedStartsAtTheFirstStep() {
    this.table.add(TenantObjects.provisioning("t1", "s1").toBuilder().provisioningStep(null).build());

    this.provisioner.provisionNext("worker-a");

    assertEquals(ALL_STEPS, this.steps.journal());
  }

  @Test
  void aFailureCreatingTheDatabaseIsRecordedAndNothingElseRuns() {
    assertFailureAt(ProvisioningStep.CREATE_DATABASE, List.of("createDatabase tenant_t1@db1"));
  }

  @Test
  void aFailureMigratingTheSchemaIsRecordedAndTheAdminIsNotSeeded() {
    assertFailureAt(ProvisioningStep.MIGRATE_SCHEMA, List.of("createDatabase tenant_t1@db1", "migrateSchema t1"));
  }

  @Test
  void aFailureSeedingTheAdminIsRecordedAfterTheEarlierStepsWereKept() {
    assertFailureAt(ProvisioningStep.SEED_ADMIN, ALL_STEPS);
  }

  @Test
  void aRetryResumesAtTheStepThatFailedAndTheHistoryShowsBothAttempts() {
    this.table.add(TenantObjects.provisioning("t1", "s1"));
    this.steps.failOn(ProvisioningStep.MIGRATE_SCHEMA, new IllegalStateException("flyway timed out"));
    this.provisioner.provisionNext("worker-a");
    this.steps.failOn(ProvisioningStep.MIGRATE_SCHEMA, null);
    this.clock.advance(Duration.ofMinutes(1));

    this.table.save(this.table.get("t1").retryProvisioning("ops", this.clock.instant()));
    this.provisioner.provisionNext("worker-b");

    assertEquals(TenantStatus.ACTIVE, this.table.get("t1").getStatus());
    assertEquals(List.of("createDatabase tenant_t1@db1", "migrateSchema t1", "migrateSchema t1", "seedAdmin t1 admin"),
        this.steps.journal());
    assertEquals(List.of("CREATE_DATABASE:OK:1", "MIGRATE_SCHEMA:FAILED:1", "MIGRATE_SCHEMA:OK:2", "SEED_ADMIN:OK:2"),
        this.table.records().stream().map(r -> r.step() + ":" + r.outcome() + ":" + r.attempt()).toList());
  }

  @Test
  void aWorkerThatLostItsLeaseStopsWithoutFailingTheTenantOrGoingOn() {
    this.table.add(TenantObjects.provisioning("t1", "s1"));
    this.table.refuseNextQueueSave();

    assertTrue(this.provisioner.provisionNext("worker-a"));

    assertEquals(List.of("createDatabase tenant_t1@db1"), this.steps.journal());
    assertEquals(TenantStatus.PROVISIONING, this.table.get("t1").getStatus());
    assertEquals(ProvisioningStep.CREATE_DATABASE, this.table.get("t1").getProvisioningStep());
    assertEquals(List.of(), this.table.records());
  }

  @Test
  void theRecordedReasonCarriesTheCausesToo() {
    this.table.add(TenantObjects.provisioning("t1", "s1"));
    this.steps.failOn(ProvisioningStep.CREATE_DATABASE,
        new RuntimeException("Failed to create database 'x'", new IllegalStateException("FATAL: no space left")));

    this.provisioner.provisionNext("worker-a");

    assertEquals("Failed to create database 'x' <- FATAL: no space left", this.table.get("t1").getProvisioningError());
  }

  @Test
  void anErrorWithoutAMessageIsNamedByItsType() {
    this.table.add(TenantObjects.provisioning("t1", "s1"));
    this.steps.failOn(ProvisioningStep.CREATE_DATABASE, new IllegalStateException());

    this.provisioner.provisionNext("worker-a");

    assertEquals("IllegalStateException", this.table.get("t1").getProvisioningError());
  }

  @Test
  void aMissingShardFailsTheStepWithAClearReason() {
    this.table.add(TenantObjects.provisioning("t1", "gone"));

    this.provisioner.provisionNext("worker-a");

    assertEquals(TenantStatus.FAILED, this.table.get("t1").getStatus());
    assertEquals("Shard not found: gone", this.table.get("t1").getProvisioningError());
    assertEquals(List.of(), this.steps.journal());
  }

  @Test
  void tenantsAreTakenOneAtATime() {
    this.table.add(TenantObjects.provisioning("t1", "s1"));
    this.table.add(TenantObjects.provisioning("t2", "s1").toBuilder().createdAt(Instant.parse("2026-11-20T09:30:00Z")).build());

    assertTrue(this.provisioner.provisionNext("worker-a"));

    assertEquals(TenantStatus.ACTIVE, this.table.get("t1").getStatus());
    assertEquals(TenantStatus.PROVISIONING, this.table.get("t2").getStatus());
    assertTrue(this.provisioner.provisionNext("worker-a"));
    assertEquals(TenantStatus.ACTIVE, this.table.get("t2").getStatus());
  }

  @Test
  void aTenantWhoseLeaseIsStillLiveIsLeftToItsOwner() {
    this.table.add(TenantObjects.provisioning("t1", "s1").toBuilder()
        .provisioningLeaseOwner("worker-b").provisioningLeaseUntil(this.clock.instant().plusSeconds(60)).build());

    assertFalse(this.provisioner.provisionNext("worker-a"));
    assertEquals(List.of(), this.steps.journal());
  }

  @Test
  void aLeaseThatRanOutIsTakenOver() {
    this.table.add(TenantObjects.provisioning("t1", "s1").toBuilder()
        .provisioningLeaseOwner("worker-b").provisioningLeaseUntil(this.clock.instant().minusSeconds(1)).build());

    assertTrue(this.provisioner.provisionNext("worker-a"));
    assertEquals(TenantStatus.ACTIVE, this.table.get("t1").getStatus());
  }

  @Test
  void aTenantThatStoppedBeingProvisionedAfterTheClaimIsLeftAlone() {
    this.table.add(TenantObjects.provisioning("t1", "s1"));
    this.table.afterNextClaim(() -> this.table.add(this.table.get("t1").toBuilder().status(TenantStatus.SUSPENDED).build()));

    assertTrue(this.provisioner.provisionNext("worker-a"));

    assertEquals(List.of(), this.steps.journal());
    assertEquals(TenantStatus.SUSPENDED, this.table.get("t1").getStatus());
  }

  @Test
  void aFailedTenantStaysWhereItIsUntilSomeoneRetriesIt() {
    this.table.add(TenantObjects.provisioning("t1", "s1").fail(ProvisioningStep.MIGRATE_SCHEMA, "boom", this.clock.instant()));

    assertFalse(this.provisioner.provisionNext("worker-a"));
  }

  @Test
  void theClaimAsksForTheConfiguredLease() {
    this.provisioner.provisionNext("worker-a");

    assertEquals(LEASE, this.table.lastLease());
  }

  private void assertFailureAt(final ProvisioningStep failing, final List<String> expectedJournal) {
    this.table.add(TenantObjects.provisioning("t1", "s1"));
    this.steps.failOn(failing, new IllegalStateException("the shard refused"));

    this.provisioner.provisionNext("worker-a");

    assertEquals(expectedJournal, this.steps.journal());
    final Tenant failed = this.table.get("t1");
    assertEquals(TenantStatus.FAILED, failed.getStatus());
    assertEquals(failing, failed.getProvisioningStep());
    assertEquals(1, failed.getProvisioningAttempts());
    assertEquals("the shard refused", failed.getProvisioningError());
    assertEquals("hash", failed.getAdminPasswordHash());
    assertNull(failed.getProvisioningLeaseOwner());
    final StepRecord last = this.table.records().get(this.table.records().size() - 1);
    assertEquals(StepRecord.Outcome.FAILED, last.outcome());
    assertEquals(failing, last.step());
    assertEquals("the shard refused", last.error());
  }
}
