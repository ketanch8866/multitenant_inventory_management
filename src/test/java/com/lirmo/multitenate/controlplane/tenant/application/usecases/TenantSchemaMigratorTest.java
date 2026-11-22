package com.lirmo.multitenate.controlplane.tenant.application.usecases;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantSchemaMigrationException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.*;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.SchemaMigrationMetrics;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantAccessPort;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantSchemaPort;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantSchemaStateRepository;
import com.lirmo.multitenate.testsupport.MutableClock;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class TenantSchemaMigratorTest {

  private static final SchemaVersion V1 = SchemaVersion.of("1");
  private static final SchemaVersion V2 = SchemaVersion.of("2");
  private static final Instant START = Instant.parse("2026-11-07T10:00:00Z");

  private final List<String> journal = new CopyOnWriteArrayList<>();
  private final Set<String> withAccess = ConcurrentHashMap.newKeySet();
  private final MutableClock clock = new MutableClock(START);
  private final InMemoryStates states = new InMemoryStates(this.withAccess);
  private final ScriptedSchemas schemas = new ScriptedSchemas(V2, this.journal);
  private final RecordingAccess access = new RecordingAccess(this.journal, this.withAccess);
  private final TenantSchemaMigrator migrator =
      new TenantSchemaMigrator(this.states, this.schemas, this.access, () -> V2, this.metrics, this.policy, this.clock);
  private final RecordingMetrics metrics = new RecordingMetrics();
  private final SchemaMigrationPolicy policy =
      new SchemaMigrationPolicy(3, Duration.ofSeconds(30), Duration.ofMinutes(10), Duration.ofSeconds(30));

  /**
   * Fails with a clear message instead of hanging the build if the call waits for something it should not.
   */
  private static <T> T returnsWithin(final Duration limit, final Supplier<T> call) throws Exception {
    try {
      return CompletableFuture.supplyAsync(call).get(limit.toMillis(), TimeUnit.MILLISECONDS);
    } catch (final TimeoutException e) {
      throw new AssertionError("the call did not return within " + limit + ": it waited for the run in progress", e);
    }
  }

  private static void awaitUntil(final BooleanSupplier condition) {
    final long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
    while (!condition.getAsBoolean()) {
      if (System.nanoTime() > deadline) {
        throw new AssertionError("condition not met within 10 seconds");
      }
      try {
        Thread.sleep(10);
      } catch (final InterruptedException e) {
        throw new AssertionError("interrupted while waiting", e);
      }
    }
  }

  private static String database(final String tenant) {
    return "tenant_" + tenant;
  }

  @Test
  void migratesOnlyTheTenantsThatAreBehind() {
    this.states.addTenant("current", V2);
    this.states.addTenant("old", V1);
    this.states.addTenant("unknown", null);

    final MigrationReport report = this.migrator.migratePending();

    assertEquals(2, report.due());
    assertEquals(2, report.migrated());
    assertEquals(Set.of("tenant_old", "tenant_unknown"), this.schemas.migratedDatabases());
    assertEquals(V2, this.states.versionOf("old"));
    assertEquals(V2, this.states.versionOf("unknown"));
  }

  @Test
  void nothingIsDoneWhenEveryTenantIsCurrent() {
    this.states.addTenant("a", V2);

    final MigrationReport report = this.migrator.migratePending();

    assertEquals(new MigrationReport(false, 0, 0, 0, 0), report);
    assertEquals(0, this.schemas.totalCalls());
    assertEquals(0, this.metrics.dueAtLastRun.get());
  }

  @Test
  void recordsTheVersionTheAdapterReportsNotTheOneItWasAskedFor() {
    this.states.addTenant("a", null);
    this.schemas.reportVersion("a", SchemaVersion.of("3"));

    this.migrator.migratePending();

    assertEquals(SchemaVersion.of("3"), this.states.versionOf("a"));
  }

  @Test
  void aFailureIsRecordedAndDoesNotStopTheOtherTenants() {
    this.states.addTenant("a", null);
    this.states.addTenant("b", null);
    this.states.addTenant("c", null);
    this.schemas.failFor("b", new IllegalStateException("db down"));

    final MigrationReport report = this.migrator.migratePending();

    assertEquals(3, report.due());
    assertEquals(2, report.migrated());
    assertEquals(1, report.failed());
    assertEquals(SchemaMigrationStatus.FAILED, this.states.statusOf("b"));
    assertEquals(1, this.states.attemptsOf("b"));
    assertTrue(this.states.errorOf("b").startsWith("IllegalStateException: db down"));
    assertEquals(SchemaMigrationStatus.MIGRATED, this.states.statusOf("a"));
    assertEquals(SchemaMigrationStatus.MIGRATED, this.states.statusOf("c"));
  }

  @Test
  void aVeryLongErrorIsCutToAThousandCharacters() {
    this.states.addTenant("a", null);
    this.schemas.failFor("a", new IllegalStateException("x".repeat(5_000)));

    this.migrator.migratePending();

    assertEquals(1_000, this.states.errorOf("a").length());
  }

  @Test
  void aFailedTenantWaitsOutItsBackoffBeforeTheNextTry() {
    this.states.addTenant("a", null);
    this.schemas.failFor("a", new IllegalStateException("db down"));

    this.migrator.migratePending();
    assertEquals(1, this.schemas.callsFor("a"));

    this.clock.advance(Duration.ofSeconds(29));
    assertEquals(0, this.migrator.migratePending().due());
    assertEquals(1, this.schemas.callsFor("a"));

    this.clock.advance(Duration.ofSeconds(1));
    assertEquals(1, this.migrator.migratePending().due());
    assertEquals(2, this.schemas.callsFor("a"));
    assertEquals(2, this.states.attemptsOf("a"));

    this.clock.advance(Duration.ofSeconds(59));
    assertEquals(0, this.migrator.migratePending().due());
    this.clock.advance(Duration.ofSeconds(1));
    assertEquals(1, this.migrator.migratePending().due());
  }

  @Test
  void aTenantThatRecoversIsMigratedAndItsFailureHistoryIsCleared() {
    this.states.addTenant("a", null);
    this.schemas.failFor("a", new IllegalStateException("db down"));
    this.migrator.migratePending();

    this.schemas.stopFailing("a");
    this.clock.advance(Duration.ofSeconds(30));
    final MigrationReport report = this.migrator.migratePending();

    assertEquals(1, report.migrated());
    assertEquals(SchemaMigrationStatus.MIGRATED, this.states.statusOf("a"));
    assertEquals(0, this.states.attemptsOf("a"));
    assertEquals(null, this.states.errorOf("a"));
  }

  @Test
  void aTenantLockedByAnotherInstanceIsSkippedWithoutRecordingAFailure() {
    this.states.addTenant("a", null);
    this.states.addTenant("b", null);
    this.schemas.lockedFor("b");

    final MigrationReport report = this.migrator.migratePending();

    assertEquals(1, report.migrated());
    assertEquals(1, report.skippedLocked());
    assertEquals(0, report.failed());
    assertEquals(Optional.empty(), this.states.findVersion("b"));
    assertEquals(SchemaMigrationStatus.NOT_STARTED, this.states.statusOf("b"));
    assertEquals(1, this.metrics.skipped.get());
  }

  @Test
  void neverRunsMoreTenantsAtOnceThanThePolicyAllows() {
    for (int i = 0; i < 12; i++) {
      this.states.addTenant("t" + i, null);
    }
    this.schemas.delay(Duration.ofMillis(50));

    final MigrationReport report = this.migrator.migratePending();

    assertEquals(12, report.migrated());
    assertTrue(this.schemas.maxConcurrent() <= 3, "ran " + this.schemas.maxConcurrent() + " at once");
    assertTrue(this.schemas.maxConcurrent() >= 2, "never ran two at once, so the pool is not parallel");
  }

  @Test
  void aSecondRunWhileOneIsInProgressDoesNothing() throws Exception {
    this.states.addTenant("a", null);
    this.schemas.holdEveryCall();
    try {
      assertTrue(this.migrator.startInBackground());
      this.schemas.awaitFirstCall();
      assertFalse(this.migrator.startInBackground());
      assertTrue(returnsWithin(Duration.ofSeconds(5), this.migrator::migratePending).alreadyRunning());
      assertEquals(1, this.schemas.totalCalls());
    } finally {
      this.schemas.release();
    }

    awaitUntil(() -> !this.migrator.migratePending().alreadyRunning());
    assertEquals(V2, this.states.versionOf("a"));
  }

  @Test
  void aRunStoppedHalfwayRecordsNothingForTheTenantsItDidNotFinish() throws Exception {
    for (int i = 0; i < 8; i++) {
      this.states.addTenant("t" + i, null);
    }
    this.schemas.blockCallsAfter(3);
    final AtomicReference<MigrationReport> report = new AtomicReference<>();
    final Thread runner = new Thread(() -> report.set(this.migrator.migratePending()));

    runner.start();
    awaitUntil(() -> this.schemas.blockedNow() >= 3);
    runner.interrupt();
    runner.join(10_000);

    assertFalse(runner.isAlive(), "the run did not stop when interrupted");
    assertEquals(3, this.states.countWithStatus(SchemaMigrationStatus.MIGRATED));
    assertEquals(0, this.states.countWithStatus(SchemaMigrationStatus.FAILED));
    assertEquals(0, report.get().failed());
    assertEquals(5, report.get().notReached());

    this.schemas.stopBlocking();
    final TenantSchemaMigrator restarted =
        new TenantSchemaMigrator(this.states, this.schemas, this.access, () -> V2, this.metrics, this.policy, this.clock);
    assertEquals(5, restarted.migratePending().migrated());
    assertEquals(8, this.states.countWithStatus(SchemaMigrationStatus.MIGRATED));
  }

  @Test
  void anInterruptFlagAloneIsEnoughToSkipRecordingAFailure() {
    this.states.addTenant("a", null);
    this.schemas.failFor("a", new RuntimeException("cut short"), true);

    final MigrationReport report = this.migrator.migratePending();

    assertEquals(0, report.failed());
    assertEquals(SchemaMigrationStatus.NOT_STARTED, this.states.statusOf("a"));
  }

  @Test
  void aFailureToRecordTheFailureDoesNotStopTheRunOrEscapeAsAnUncaughtError() {
    this.states.addTenant("a", null);
    this.states.addTenant("b", null);
    this.schemas.failFor("a", new IllegalStateException("db down"));
    this.states.failWhenRecordingFailures();
    final List<Throwable> uncaught = new CopyOnWriteArrayList<>();
    final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
    Thread.setDefaultUncaughtExceptionHandler((thread, error) -> uncaught.add(error));
    final MigrationReport report;
    try {
      report = this.migrator.migratePending();
    } finally {
      Thread.setDefaultUncaughtExceptionHandler(previous);
    }

    assertEquals(1, report.failed());
    assertEquals(1, report.migrated());
    assertEquals(SchemaMigrationStatus.MIGRATED, this.states.statusOf("b"));
    assertEquals(List.of(), uncaught);
  }

  @Test
  void theMetricsSeeEveryOutcome() {
    this.states.addTenant("ok1", null);
    this.states.addTenant("ok2", null);
    this.states.addTenant("bad", null);
    this.states.addTenant("busy", null);
    this.schemas.failFor("bad", new IllegalStateException("db down"));
    this.schemas.lockedFor("busy");

    this.migrator.migratePending();

    assertEquals(4, this.metrics.dueAtLastRun.get());
    assertEquals(2, this.metrics.migrated.get());
    assertEquals(1, this.metrics.failed.get());
    assertEquals(1, this.metrics.skipped.get());
  }

  @Test
  void aMigratedTenantAlsoGetsItsDatabaseAccessPrepared() {
    this.states.addTenantWithoutAccess("a", null);

    this.migrator.migratePending();

    assertTrue(this.withAccess.contains("a"));
    assertEquals(V2, this.states.versionOf("a"));
  }

  @Test
  void accessIsPreparedAfterTheSchemaNeverBefore() {
    this.states.addTenantWithoutAccess("a", null);

    this.migrator.migratePending();

    assertEquals(List.of("schema tenant_a", "access a"), this.journal);
  }

  @Test
  void aTenantAtTheRequiredVersionButWithoutAccessIsStillDue() {
    this.states.addTenantWithoutAccess("a", V2);

    final MigrationReport first = this.migrator.migratePending();
    final MigrationReport second = this.migrator.migratePending();

    assertEquals(1, first.due());
    assertEquals(1, first.migrated());
    assertEquals(0, second.due());
  }

  @Test
  void accessIsNotTouchedForTenantsThatNeedNothing() {
    this.states.addTenant("a", V2);

    this.migrator.migratePending();

    assertTrue(this.journal.isEmpty(), this.journal.toString());
  }

  @Test
  void aTenantWhoseSchemaIsLockedIsNotGivenAccessEither() {
    this.states.addTenantWithoutAccess("a", null);
    this.schemas.lockedFor("a");

    final MigrationReport report = this.migrator.migratePending();

    assertEquals(1, report.skippedLocked());
    assertTrue(this.journal.stream().noneMatch(entry -> entry.startsWith("access")), this.journal.toString());
  }

  @Test
  void aTenantWhoseAccessIsLockedIsSkippedAndNothingIsRecorded() {
    this.states.addTenantWithoutAccess("a", null);
    this.access.lockedFor("a");

    final MigrationReport report = this.migrator.migratePending();

    assertEquals(1, report.skippedLocked());
    assertEquals(0, report.failed());
    assertEquals(Optional.empty(), this.states.findVersion("a"));
    assertEquals(SchemaMigrationStatus.NOT_STARTED, this.states.statusOf("a"));
  }

  @Test
  void aFailureToPrepareAccessIsRecordedAsAFailureAndTheVersionIsNotRecorded() {
    this.states.addTenantWithoutAccess("a", null);
    this.access.failFor("a", new IllegalStateException("role could not be created"));

    final MigrationReport report = this.migrator.migratePending();

    assertEquals(1, report.failed());
    assertEquals(SchemaMigrationStatus.FAILED, this.states.statusOf("a"));
    assertEquals(null, this.states.versionOf("a"));
    assertTrue(this.states.errorOf("a").contains("role could not be created"));
  }

  @Test
  void migrateOnePreparesAccessToo() {
    this.migrator.migrateOne("t1", new TenantMigrationTarget("shard.test", 5432, "tenant_t1"));

    assertEquals(List.of("schema tenant_t1", "access t1"), this.journal);
  }

  @Test
  void migrateOneRecordsNothingWhenAccessIsLockedElsewhere() {
    this.access.lockedFor("t1");

    final MigrationOutcome outcome = this.migrator.migrateOne("t1", new TenantMigrationTarget("shard.test", 5432, "tenant_t1"));

    assertInstanceOf(MigrationOutcome.LockedByAnotherInstance.class, outcome);
    assertEquals(Optional.empty(), this.states.findVersion("t1"));
  }

  @Test
  void statusCountsATenantWithoutAccessAsBehind() {
    this.states.addTenantWithoutAccess("a", V2);
    this.states.addTenant("b", V2);

    final SchemaStatusReport status = this.migrator.status();

    assertEquals(1, status.current());
    assertEquals(1, status.behind());
  }

  @Test
  void migrateOneRecordsTheVersionForTheProvisioningFlow() {
    final MigrationOutcome outcome = this.migrator.migrateOne("t1", new TenantMigrationTarget("shard.test", 5432, "tenant_t1"));

    assertEquals(V2, assertInstanceOf(MigrationOutcome.Migrated.class, outcome).version());
    assertEquals(V2, this.states.versionOf("t1"));
  }

  @Test
  void migrateOneLeavesTheStateAloneWhenAnotherInstanceHoldsTheLock() {
    this.schemas.lockedFor("t1");

    final MigrationOutcome outcome = this.migrator.migrateOne("t1", new TenantMigrationTarget("shard.test", 5432, "tenant_t1"));

    assertInstanceOf(MigrationOutcome.LockedByAnotherInstance.class, outcome);
    assertEquals(Optional.empty(), this.states.findVersion("t1"));
  }

  @Test
  void migrateOneLetsAFailurePropagateAndRecordsNothing() {
    this.schemas.failFor("t1", new IllegalStateException("db down"));

    assertThrows(IllegalStateException.class,
        () -> this.migrator.migrateOne("t1", new TenantMigrationTarget("shard.test", 5432, "tenant_t1")));

    assertEquals(Optional.empty(), this.states.findVersion("t1"));
    assertEquals(SchemaMigrationStatus.NOT_STARTED, this.states.statusOf("t1"));
  }

  @Test
  void statusCountsCurrentBehindAndFailedTenants() {
    this.states.addTenant("ok", V2);
    this.states.addTenant("old", V1);
    this.states.addTenant("new", null);
    this.states.addTenant("broken", V1);
    this.states.recordFailed("broken", "boom", START);

    final SchemaStatusReport status = this.migrator.status();

    assertEquals(V2, status.required());
    assertEquals(4, status.tenants());
    assertEquals(1, status.current());
    assertEquals(3, status.behind());
    assertEquals(1, status.failed());
    assertEquals(1, status.failures().size());
    assertEquals("broken", status.failures().get(0).tenantId());
    assertEquals("boom", status.failures().get(0).lastError());
  }

  @Test
  void statusListsAtMostAHundredFailuresButCountsThemAll() {
    for (int i = 0; i < 150; i++) {
      this.states.addTenant("t" + i, V1);
      this.states.recordFailed("t" + i, "boom", START);
    }

    final SchemaStatusReport status = this.migrator.status();

    assertEquals(150, status.failed());
    assertEquals(100, status.failures().size());
  }

  private static final class InMemoryStates implements TenantSchemaStateRepository {

    private final List<String> tenants = new CopyOnWriteArrayList<>();
    private final Map<String, Row> rows = new ConcurrentHashMap<>();
    private final Set<String> withAccess;
    private volatile boolean failWhenRecordingFailures;
    InMemoryStates(final Set<String> withAccess) {
      this.withAccess = withAccess;
    }

    void addTenantWithoutAccess(final String id, final SchemaVersion version) {
      addTenant(id, version);
      this.withAccess.remove(id);
    }

    void addTenant(final String id, final SchemaVersion version) {
      this.tenants.add(id);
      this.withAccess.add(id);
      if (version != null) {
        this.rows.put(id, new Row(version, SchemaMigrationStatus.MIGRATED, 0, null, null));
      }
    }

    void failWhenRecordingFailures() {
      this.failWhenRecordingFailures = true;
    }

    SchemaVersion versionOf(final String id) {
      final Row row = this.rows.get(id);
      return row == null ? null : row.version();
    }

    SchemaMigrationStatus statusOf(final String id) {
      final Row row = this.rows.get(id);
      return row == null ? SchemaMigrationStatus.NOT_STARTED : row.status();
    }

    int attemptsOf(final String id) {
      return this.rows.get(id).attempts();
    }

    String errorOf(final String id) {
      return this.rows.get(id).error();
    }

    int countWithStatus(final SchemaMigrationStatus status) {
      return (int) this.rows.values().stream().filter(row -> row.status() == status).count();
    }

    @Override
    public List<TenantSchemaCandidate> findActiveCandidates() {
      return this.tenants.stream().map(this::candidate).toList();
    }

    private TenantSchemaCandidate candidate(final String id) {
      final TenantMigrationTarget target = new TenantMigrationTarget("shard.test", 5432, database(id));
      final Row row = this.rows.get(id);
      if (row == null) {
        return new TenantSchemaCandidate(id, target, null, SchemaMigrationStatus.NOT_STARTED, 0, null, null, this.withAccess.contains(id));
      }
      return new TenantSchemaCandidate(id, target, row.version(), row.status(), row.attempts(), row.error(), row.lastAttemptAt(),
          this.withAccess.contains(id));
    }

    @Override
    public Optional<SchemaVersion> findVersion(final String tenantId) {
      final Row row = this.rows.get(tenantId);
      return row == null ? Optional.empty() : Optional.ofNullable(row.version());
    }

    @Override
    public void recordMigrated(final String tenantId, final SchemaVersion version, final Instant at) {
      this.rows.put(tenantId, new Row(version, SchemaMigrationStatus.MIGRATED, 0, null, at));
    }

    @Override
    public void recordFailed(final String tenantId, final String error, final Instant at) {
      if (this.failWhenRecordingFailures) {
        throw new IllegalStateException("master database is down");
      }
      this.rows.merge(tenantId, new Row(null, SchemaMigrationStatus.FAILED, 1, error, at),
          (old, fresh) -> new Row(old.version(), SchemaMigrationStatus.FAILED, old.attempts() + 1, error, at));
    }

    private record Row(SchemaVersion version, SchemaMigrationStatus status,
                       int attempts, String error, Instant lastAttemptAt) {
    }
  }

  private static final class ScriptedSchemas implements TenantSchemaPort {

    private final SchemaVersion defaultVersion;
    private final List<String> journal;
    private final Map<String, RuntimeException> failures = new ConcurrentHashMap<>();
    private final Set<String> failingWithInterruptFlag = ConcurrentHashMap.newKeySet();
    private final Set<String> locked = ConcurrentHashMap.newKeySet();
    private final Set<String> migrated = ConcurrentHashMap.newKeySet();
    private final Map<String, SchemaVersion> versions = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> calls = new ConcurrentHashMap<>();
    private final AtomicInteger totalCalls = new AtomicInteger();
    private final AtomicInteger inFlight = new AtomicInteger();
    private final AtomicInteger maxInFlight = new AtomicInteger();
    private final AtomicInteger blockedNow = new AtomicInteger();
    private final CountDownLatch firstCall = new CountDownLatch(1);
    private volatile CountDownLatch hold;
    private volatile long delayMillis;
    private volatile int blockAfter = -1;

    ScriptedSchemas(final SchemaVersion defaultVersion, final List<String> journal) {
      this.defaultVersion = defaultVersion;
      this.journal = journal;
    }

    void failFor(final String tenant, final RuntimeException failure) {
      this.failures.put(database(tenant), failure);
    }

    void failFor(final String tenant, final RuntimeException failure, final boolean withInterruptFlag) {
      failFor(tenant, failure);
      if (withInterruptFlag) {
        this.failingWithInterruptFlag.add(database(tenant));
      }
    }

    void stopFailing(final String tenant) {
      this.failures.remove(database(tenant));
    }

    void lockedFor(final String tenant) {
      this.locked.add(database(tenant));
    }

    void reportVersion(final String tenant, final SchemaVersion version) {
      this.versions.put(database(tenant), version);
    }

    void delay(final Duration duration) {
      this.delayMillis = duration.toMillis();
    }

    void holdEveryCall() {
      this.hold = new CountDownLatch(1);
    }

    void release() {
      this.hold.countDown();
    }

    void awaitFirstCall() {
      try {
        assertTrue(this.firstCall.await(10, TimeUnit.SECONDS), "the port was never called");
      } catch (final InterruptedException e) {
        throw new AssertionError("interrupted", e);
      }
    }

    void blockCallsAfter(final int calls) {
      this.blockAfter = calls;
    }

    void stopBlocking() {
      this.blockAfter = -1;
    }

    int blockedNow() {
      return this.blockedNow.get();
    }

    int totalCalls() {
      return this.totalCalls.get();
    }

    int callsFor(final String tenant) {
      final AtomicInteger count = this.calls.get(database(tenant));
      return count == null ? 0 : count.get();
    }

    int maxConcurrent() {
      return this.maxInFlight.get();
    }

    Set<String> migratedDatabases() {
      return new LinkedHashSet<>(this.migrated);
    }

    @Override
    public MigrationOutcome migrate(final TenantMigrationTarget target) {
      final String db = target.dbName();
      this.journal.add("schema " + db);
      final int call = this.totalCalls.incrementAndGet();
      this.calls.computeIfAbsent(db, key -> new AtomicInteger()).incrementAndGet();
      this.maxInFlight.accumulateAndGet(this.inFlight.incrementAndGet(), Math::max);
      try {
        this.firstCall.countDown();
        pauseIfAsked(call);
        return outcomeFor(db);
      } finally {
        this.inFlight.decrementAndGet();
      }
    }

    private MigrationOutcome outcomeFor(final String db) {
      final RuntimeException failure = this.failures.get(db);
      if (failure != null) {
        if (this.failingWithInterruptFlag.contains(db)) {
          Thread.currentThread().interrupt();
        }
        throw failure;
      }
      if (this.locked.contains(db)) {
        return new MigrationOutcome.LockedByAnotherInstance();
      }
      this.migrated.add(db);
      return new MigrationOutcome.Migrated(this.versions.getOrDefault(db, this.defaultVersion));
    }

    private void pauseIfAsked(final int call) {
      try {
        if (this.delayMillis > 0) {
          Thread.sleep(this.delayMillis);
        }
        if (this.hold != null && !this.hold.await(30, TimeUnit.SECONDS)) {
          throw new IllegalStateException("a held call was never released");
        }
        if (this.blockAfter >= 0 && call > this.blockAfter) {
          this.blockedNow.incrementAndGet();
          Thread.sleep(Long.MAX_VALUE);
        }
      } catch (final InterruptedException e) {
        throw new TenantSchemaMigrationException("interrupted while migrating", e);
      }
    }
  }

  private static final class RecordingAccess implements TenantAccessPort {
    private final List<String> journal;
    private final Set<String> withAccess;
    private final Set<String> locked = ConcurrentHashMap.newKeySet();
    private final Map<String, RuntimeException> failures = new ConcurrentHashMap<>();

    RecordingAccess(final List<String> journal, final Set<String> withAccess) {
      this.journal = journal;
      this.withAccess = withAccess;
    }

    void lockedFor(final String tenantId) {
      this.locked.add(tenantId);
    }

    void failFor(final String tenantId, final RuntimeException failure) {
      this.failures.put(tenantId, failure);
    }

    @Override
    public AccessOutcome ensureAccess(final TenantAccessTarget target) {
      final String tenantId = target.tenantId();
      this.journal.add("access " + tenantId);
      final RuntimeException failure = this.failures.get(tenantId);
      if (failure != null) {
        throw failure;
      }
      if (this.locked.contains(tenantId)) {
        return new AccessOutcome.LockedByAnotherInstance();
      }
      this.withAccess.add(tenantId);
      return new AccessOutcome.Ready();
    }

    @Override
    public AccessOutcome rotatePassword(final TenantAccessTarget target) {
      throw new UnsupportedOperationException("the migrator never rotates passwords");
    }
  }

  private static final class RecordingMetrics implements SchemaMigrationMetrics {
    private final AtomicInteger dueAtLastRun = new AtomicInteger(-1);
    private final AtomicInteger migrated = new AtomicInteger();
    private final AtomicInteger failed = new AtomicInteger();
    private final AtomicInteger skipped = new AtomicInteger();

    @Override
    public void runStarted(final int dueTenants) {
      this.dueAtLastRun.set(dueTenants);
    }

    @Override
    public void migrated(final Duration took) {
      this.migrated.incrementAndGet();
    }

    @Override
    public void failed(final Duration took) {
      this.failed.incrementAndGet();
    }

    @Override
    public void skippedLocked() {
      this.skipped.incrementAndGet();
    }
  }
}
