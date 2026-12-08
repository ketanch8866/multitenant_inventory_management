package com.lirmo.multitenate.controlplane.tenant.infrastructure.provisioning;

import com.lirmo.multitenate.controlplane.tenant.domain.model.ProvisioningStep;
import com.lirmo.multitenate.controlplane.tenant.domain.model.StepRecord;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.shared.id.UuidV7Generator;
import com.lirmo.multitenate.testsupport.PostgresTestSupport;
import com.lirmo.multitenate.testsupport.TenantFixtures;
import com.lirmo.multitenate.testsupport.TenantObjects;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The provisioning queue against a real PostgreSQL. What matters here is what the SQL does under contention and what
 * it refuses: the same tenant never goes to two workers, and nobody can store a change without holding the lease.
 */
class JdbcTenantProvisioningQueueIT {

  private static final Instant NOW = Instant.parse("2026-11-20T10:00:00Z");
  private static final Duration LEASE = Duration.ofMinutes(5);

  private final DataSource master = PostgresTestSupport.newDatabase("master");
  private final String shardId;
  private final JdbcTenantProvisioningQueue queue;

  JdbcTenantProvisioningQueueIT() {
    Flyway.configure().dataSource(this.master).locations("classpath:db/migration/master").load().migrate();
    this.shardId = TenantFixtures.insertShard(this.master, PostgresTestSupport.host(), PostgresTestSupport.port());
    this.queue = new JdbcTenantProvisioningQueue(this.master, new UuidV7Generator(Clock.systemUTC()));
  }

  @Test
  void claimingTakesTheOldestWaitingTenantAndLeasesItToTheOwner() {
    final String older = waitingTenant();
    final String newer = waitingTenant();
    setCreatedAt(older, "2 hours");
    setCreatedAt(newer, "1 hour");

    final Optional<String> claimed = this.queue.claimNext("w1", NOW, LEASE);

    assertEquals(Optional.of(older), claimed);
    assertEquals(Optional.of("w1"), text("provisioning_lease_owner", older));
    assertEquals(Optional.of(String.valueOf(NOW.plus(LEASE).getEpochSecond())), text("extract(epoch FROM provisioning_lease_until)::bigint", older));
    assertEquals(Optional.of("1"), text("version", older));
    assertEquals(Optional.empty(), text("provisioning_lease_owner", newer));
  }

  @Test
  void aTenantWhoseLeaseIsLiveIsNotClaimedAgain() {
    waitingTenant();

    assertTrue(this.queue.claimNext("w1", NOW, LEASE).isPresent());

    assertEquals(Optional.empty(), this.queue.claimNext("w2", NOW.plusSeconds(60), LEASE));
  }

  @Test
  void aLeaseThatRanOutCanBeTakenOverByAnotherOwner() {
    final String id = waitingTenant();
    this.queue.claimNext("w1", NOW, Duration.ofMinutes(1));

    final Optional<String> taken = this.queue.claimNext("w2", NOW.plusSeconds(120), LEASE);

    assertEquals(Optional.of(id), taken);
    assertEquals(Optional.of("w2"), text("provisioning_lease_owner", id));
  }

  @Test
  void onlyTenantsThatAreWaitingAreClaimed() {
    for (final String status : List.of("ACTIVE", "FAILED", "SUSPENDED", "INACTIVE")) {
      TenantFixtures.insertTenant(this.master, this.shardId, dbName(), status, false);
    }
    final String deleted = TenantFixtures.insertTenant(this.master, this.shardId, dbName(), "PROVISIONING", true);
    exec("UPDATE tenants SET provisioning_step = 'CREATE_DATABASE' WHERE id = :id", deleted);

    assertEquals(Optional.empty(), this.queue.claimNext("w1", NOW, LEASE));
  }

  @Test
  void workersClaimingAtTheSameTimeNeverGetTheSameTenant() throws Exception {
    for (int i = 0; i < 5; i++) {
      waitingTenant();
    }
    final List<String> claimed = Collections.synchronizedList(new ArrayList<>());
    final ExecutorService pool = Executors.newFixedThreadPool(20);
    final CountDownLatch start = new CountDownLatch(1);
    final List<Future<?>> workers = new ArrayList<>();
    for (int i = 0; i < 20; i++) {
      final String owner = "w" + i;
      workers.add(pool.submit(() -> {
        start.await();
        Optional<String> next = this.queue.claimNext(owner, NOW, LEASE);
        while (next.isPresent()) {
          claimed.add(next.get());
          next = this.queue.claimNext(owner, NOW, LEASE);
        }
        return null;
      }));
    }
    start.countDown();
    for (final Future<?> worker : workers) {
      worker.get(60, TimeUnit.SECONDS);
    }
    pool.shutdown();
    Optional<String> leftover = this.queue.claimNext("drain", NOW, LEASE);
    while (leftover.isPresent()) {
      claimed.add(leftover.get());
      leftover = this.queue.claimNext("drain", NOW, LEASE);
    }

    assertEquals(5, claimed.size());
    assertEquals(5, new HashSet<>(claimed).size());
  }

  @Test
  void savingAStepStoresItWritesTheHistoryAndMovesTheVersionOn() {
    final String id = waitingTenant();
    this.queue.claimNext("w1", NOW, LEASE);
    final Tenant before = held(id, "w1", ProvisioningStep.CREATE_DATABASE);
    final Instant finished = NOW.plusSeconds(5);

    final boolean saved = this.queue.save("w1", before,
        before.completeStep(ProvisioningStep.CREATE_DATABASE, finished),
        StepRecord.ok(ProvisioningStep.CREATE_DATABASE, 1, NOW, finished));

    assertTrue(saved);
    assertEquals(Optional.of("MIGRATE_SCHEMA"), text("provisioning_step", id));
    assertEquals(Optional.of("PROVISIONING"), text("status", id));
    assertEquals(Optional.of("w1"), text("provisioning_lease_owner", id));
    assertEquals(Optional.of("2"), text("version", id));
    assertEquals(List.of("CREATE_DATABASE:OK:1"), history(id));
  }

  @Test
  void savingTheLastStepActivatesTheTenantAndDropsTheAdminHash() {
    final String id = waitingTenant();
    exec("UPDATE tenants SET provisioning_step = 'SEED_ADMIN' WHERE id = :id", id);
    this.queue.claimNext("w1", NOW, LEASE);
    final Tenant before = held(id, "w1", ProvisioningStep.SEED_ADMIN);
    final Instant finished = NOW.plusSeconds(5);

    assertTrue(this.queue.save("w1", before, before.completeStep(ProvisioningStep.SEED_ADMIN, finished),
        StepRecord.ok(ProvisioningStep.SEED_ADMIN, 1, NOW, finished)));

    assertEquals(Optional.of("ACTIVE"), text("status", id));
    assertEquals(Optional.empty(), text("admin_password", id));
    assertEquals(Optional.empty(), text("provisioning_step", id));
    assertEquals(Optional.empty(), text("provisioning_lease_owner", id));
    assertEquals(Optional.of(String.valueOf(finished.getEpochSecond())), text("extract(epoch FROM activated_at)::bigint", id));
  }

  @Test
  void aFailureIsStoredWithItsStepItsReasonAndTheAttempt() {
    final String id = waitingTenant();
    this.queue.claimNext("w1", NOW, LEASE);
    final Tenant before = held(id, "w1", ProvisioningStep.CREATE_DATABASE);
    final Instant finished = NOW.plusSeconds(5);

    assertTrue(this.queue.save("w1", before,
        before.fail(ProvisioningStep.CREATE_DATABASE, "no space left", finished),
        StepRecord.failed(ProvisioningStep.CREATE_DATABASE, 1, NOW, finished, "no space left")));

    assertEquals(Optional.of("FAILED"), text("status", id));
    assertEquals(Optional.of("CREATE_DATABASE"), text("provisioning_step", id));
    assertEquals(Optional.of("no space left"), text("provisioning_error", id));
    assertEquals(Optional.of("1"), text("provisioning_attempts", id));
    assertEquals(Optional.empty(), text("provisioning_lease_owner", id));
    assertEquals(Optional.of("hash"), text("admin_password", id));
    assertEquals(List.of("CREATE_DATABASE:FAILED:1"), history(id));
  }

  @Test
  void aSaveFromWorkerThatDoesNotHoldTheLeaseChangesNothing() {
    final String id = waitingTenant();
    this.queue.claimNext("w1", NOW, LEASE);
    final Tenant before = held(id, "w1", ProvisioningStep.CREATE_DATABASE);

    assertFalse(this.queue.save("w2", before,
        before.completeStep(ProvisioningStep.CREATE_DATABASE, NOW),
        StepRecord.ok(ProvisioningStep.CREATE_DATABASE, 1, NOW, NOW)));

    assertEquals(Optional.of("CREATE_DATABASE"), text("provisioning_step", id));
    assertEquals(Optional.of("1"), text("version", id));
    assertEquals(List.of(), history(id));
  }

  @Test
  void aSaveBasedOnAnOlderVersionChangesNothing() {
    final String id = waitingTenant();
    this.queue.claimNext("w1", NOW, LEASE);
    final Tenant stale = held(id, "w1", ProvisioningStep.CREATE_DATABASE).toBuilder().version(0L).build();

    assertFalse(this.queue.save("w1", stale,
        stale.completeStep(ProvisioningStep.CREATE_DATABASE, NOW),
        StepRecord.ok(ProvisioningStep.CREATE_DATABASE, 1, NOW, NOW)));

    assertEquals(List.of(), history(id));
  }

  private String waitingTenant() {
    final String id = TenantFixtures.insertTenant(this.master, this.shardId, dbName(), "PROVISIONING", false);
    exec("UPDATE tenants SET provisioning_step = 'CREATE_DATABASE', admin_password = 'hash' WHERE id = :id", id);
    return id;
  }

  private Tenant held(final String id, final String owner, final ProvisioningStep step) {
    return TenantObjects.provisioning(id, this.shardId).toBuilder()
        .provisioningStep(step)
        .provisioningLeaseOwner(owner)
        .version(Long.parseLong(text("version", id).orElseThrow()))
        .build();
  }

  private static String dbName() {
    return "tenant_" + UUID.randomUUID().toString().replace("-", "");
  }

  private void setCreatedAt(final String id, final String ago) {
    JdbcClient.create(this.master)
        .sql("UPDATE tenants SET created_at = now() - CAST(:ago AS INTERVAL) WHERE id = :id")
        .param("ago", ago)
        .param("id", id)
        .update();
  }

  private void exec(final String sql, final String id) {
    JdbcClient.create(this.master).sql(sql).param("id", id).update();
  }

  private Optional<String> text(final String expression, final String id) {
    return JdbcClient.create(this.master)
        .sql("SELECT (" + expression + ")::text FROM tenants WHERE id = :id")
        .param("id", id)
        .query(String.class)
        .optional();
  }

  private List<String> history(final String id) {
    return JdbcClient.create(this.master)
        .sql("SELECT step || ':' || outcome || ':' || attempt FROM tenant_provisioning_steps "
            + "WHERE tenant_id = :id ORDER BY finished_at, step")
        .param("id", id)
        .query(String.class)
        .list();
  }
}
