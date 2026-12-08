package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantPoolsBusyException;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantSchemaOutdatedException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantDbCredentials;
import com.lirmo.multitenate.testsupport.FakePools;
import com.lirmo.multitenate.testsupport.MutableClock;
import com.lirmo.multitenate.testsupport.RecordingPoolMetrics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TenantPoolManagerTest {

  private static final Instant START = Instant.parse("2026-12-01T10:00:00Z");

  private final MutableClock clock = new MutableClock(START);
  private final FakePools pools = new FakePools();
  private final RecordingPoolMetrics metrics = new RecordingPoolMetrics();
  private final ExecutorService threads = Executors.newCachedThreadPool();
  /** A budget of 10 connections per server and 5 per tenant: two tenants' pools fit on a server. */
  private final TenantPoolManager manager = manager(10, 5);

  @AfterEach
  void stopThreads() {
    this.threads.shutdownNow();
  }

  @Test
  void aTenantsPoolIsMadeOnceFromItsConnectionInfo() {
    final AtomicInteger lookups = new AtomicInteger();

    final TenantPool first = this.manager.pool("t1", () -> {
      lookups.incrementAndGet();
      return info("db1", 5432, "t1", "pw");
    });
    final TenantPool second = this.manager.pool("t1", () -> {
      lookups.incrementAndGet();
      return info("db1", 5432, "t1", "pw");
    });

    assertSame(first, second);
    assertEquals(1, lookups.get());
    assertEquals(List.of("t1@db1:5432"), this.pools.created);
    assertEquals(1, this.manager.openPools());
  }

  @Test
  void tenantsOnTheSameServerShareItsBudget() {
    this.manager.pool("t1", () -> info("db1", 5432, "t1", "pw"));
    this.manager.pool("t2", () -> info("db1", 5432, "t2", "pw"));

    this.manager.pool("t3", () -> info("db1", 5432, "t3", "pw"));

    assertTrue(this.pools.poolOf("t1").closed);
    assertFalse(this.pools.poolOf("t2").closed);
    assertFalse(this.pools.poolOf("t3").closed);
    assertEquals(2, this.manager.openPools());
  }

  @Test
  void aServerIsToldApartByItsPortAsWellAsItsHost() {
    this.manager.pool("t1", () -> info("db1", 5432, "t1", "pw"));
    this.manager.pool("t2", () -> info("db1", 5433, "t2", "pw"));
    this.manager.pool("t3", () -> info("db1", 5434, "t3", "pw"));

    assertEquals(0, this.pools.created.size() - this.manager.openPools());
    assertEquals(Set.of("db1:5432", "db1:5433", "db1:5434"), this.metrics.shards.keySet());
  }

  @Test
  void tenantsOnDifferentServersDoNotShareABudget() {
    this.manager.pool("t1", () -> info("db1", 5432, "t1", "pw"));
    this.manager.pool("t2", () -> info("db1", 5432, "t2", "pw"));
    this.manager.pool("t3", () -> info("db2", 5432, "t3", "pw"));
    this.manager.pool("t4", () -> info("db2", 5432, "t4", "pw"));

    assertEquals(4, this.manager.openPools());
    assertEquals(0, this.pools.created.size() - 4);
    assertFalse(this.pools.poolOf("t1").closed);
  }

  @Test
  void evictingClosesThePoolAndTheNextRequestAsksForTheCredentialsAgain() {
    final AtomicInteger lookups = new AtomicInteger();
    this.manager.pool("t1", () -> info("db1", 5432, "t1", "old-password"));
    final FakePools.FakePool before = this.pools.poolOf("t1");

    this.manager.evict("t1");
    this.manager.pool("t1", () -> {
      lookups.incrementAndGet();
      return info("db1", 5432, "t1", "new-password");
    });

    assertTrue(before.closed);
    assertEquals(1, lookups.get());
    assertEquals("new-password", this.pools.poolOf("t1").credentials.password());
    assertEquals(1, this.manager.openPools());
  }

  @Test
  void whatTheLookupThrowsReachesTheCallerAsItIsAndNothingIsKept() {
    final TenantSchemaOutdatedException refusal = new TenantSchemaOutdatedException(Duration.ofSeconds(30));

    final TenantSchemaOutdatedException thrown = assertThrows(TenantSchemaOutdatedException.class,
        () -> this.manager.pool("t1", () -> {
          throw refusal;
        }));

    assertSame(refusal, thrown);
    assertEquals(0, this.manager.openPools());
    assertTrue(this.pools.created.isEmpty());
  }

  @Test
  void aPoolThatCouldNotBeMadeIsNotKeptAndTheNextRequestTriesAgain() {
    this.pools.failWith = new IllegalStateException("password authentication failed");

    final IllegalStateException failure = assertThrows(IllegalStateException.class,
        () -> this.manager.pool("t1", () -> info("db1", 5432, "t1", "pw")));
    this.pools.failWith = null;

    assertEquals("password authentication failed", failure.getMessage());
    assertEquals(0, this.manager.openPools());
    this.manager.pool("t1", () -> info("db1", 5432, "t1", "pw"));
    assertEquals(1, this.manager.openPools());
  }

  @Test
  void aServerWhoseConnectionsAreAllSpokenForGivesAServiceUnavailableAnswer() throws Exception {
    this.pools.gate = new CountDownLatch(1);
    final CompletableFuture<TenantPool> a = CompletableFuture.supplyAsync(
        () -> this.manager.pool("a", () -> info("db1", 5432, "a", "pw")), this.threads);
    final CompletableFuture<TenantPool> b = CompletableFuture.supplyAsync(
        () -> this.manager.pool("b", () -> info("db1", 5432, "b", "pw")), this.threads);
    waitUntil(() -> this.metrics.shards.containsKey("db1:5432") && this.metrics.shards.get("db1:5432").getAsInt() == 10);

    final TenantPoolsBusyException busy = assertThrows(TenantPoolsBusyException.class,
        () -> this.manager.pool("c", () -> info("db1", 5432, "c", "pw")));

    assertEquals(1, busy.getRetryAfterSeconds());
    this.pools.gate.countDown();
    a.get(5, TimeUnit.SECONDS);
    b.get(5, TimeUnit.SECONDS);
    assertEquals(2, this.manager.openPools());
  }

  @Test
  void idlePoolsAreClosedAndTheNumberIsReported() {
    this.manager.pool("t1", () -> info("db1", 5432, "t1", "pw"));
    this.manager.pool("t2", () -> info("db2", 5432, "t2", "pw"));
    this.clock.advance(Duration.ofMinutes(11));

    final int closed = this.manager.sweepIdle();

    assertEquals(2, closed);
    assertEquals(0, this.manager.openPools());
    assertTrue(this.pools.poolOf("t1").closed);
    assertTrue(this.pools.poolOf("t2").closed);
  }

  @Test
  void theMetricsHearOfEveryPoolMadeAndClosed() {
    this.manager.pool("t1", () -> info("db1", 5432, "t1", "pw"));
    this.manager.pool("t2", () -> info("db1", 5432, "t2", "pw"));
    this.manager.pool("t3", () -> info("db1", 5432, "t3", "pw"));
    this.manager.evict("t3");

    assertEquals(3, this.metrics.loads.size());
    assertEquals(List.of("MAKING_ROOM", "INVALIDATED"), this.metrics.closures);
    assertEquals(Set.of("db1:5432"), this.metrics.shards.keySet());
    assertEquals(5, this.metrics.shards.get("db1:5432").getAsInt());
    assertEquals(1, this.metrics.openPoolReaders.size());
    assertEquals(1, this.metrics.openPoolReaders.get(0).getAsInt());
  }

  @Test
  void aBudgetThatCannotHoldOneTenantsPoolIsRefusedAtStartUp() {
    assertThrows(IllegalArgumentException.class, () -> manager(4, 5));
  }

  @Test
  void aBudgetOfExactlyOnePoolIsAllowed() {
    final TenantPoolManager small = manager(5, 5);
    small.pool("t1", () -> info("db1", 5432, "t1", "pw"));
    small.pool("t2", () -> info("db1", 5432, "t2", "pw"));

    assertEquals(1, small.openPools());
    assertTrue(this.pools.poolOf("t1").closed);
  }

  @Test
  void shuttingDownClosesEveryPool() {
    this.manager.pool("t1", () -> info("db1", 5432, "t1", "pw"));
    this.manager.pool("t2", () -> info("db2", 5432, "t2", "pw"));

    this.manager.shutdown();

    assertEquals(0, this.pools.open());
    assertEquals(0, this.manager.openPools());
  }

  private TenantPoolManager manager(final int budget, final int poolSize) {
    return new TenantPoolManager(new TenantPoolProperties("org.postgresql.Driver", poolSize),
        new TenantPoolCacheProperties(Duration.ofMinutes(10), budget, 0), this.pools, this.metrics, this.clock,
        Runnable::run);
  }

  private static TenantConnectionInfo info(final String host, final int port, final String tenantId, final String password) {
    return new TenantConnectionInfo(host, port, DbName.ofRaw("tenant_" + tenantId),
        new TenantDbCredentials("t_" + tenantId, password));
  }

  private static void waitUntil(final java.util.function.BooleanSupplier condition) throws InterruptedException {
    final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
    while (!condition.getAsBoolean()) {
      if (System.nanoTime() > deadline) {
        throw new AssertionError("The condition did not come true in time");
      }
      Thread.sleep(10);
    }
  }
}
