package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import com.lirmo.multitenate.testsupport.MutableClock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PoolCacheTest {

  private static final Instant START = Instant.parse("2026-12-01T10:00:00Z");

  /** Stands in for a pool: "closed" is what a real pool does on close(). */
  private static final class Pool {
    private final String name;
    private volatile boolean closed;

    Pool(final String name) {
      this.name = name;
    }
  }

  private final MutableClock clock = new MutableClock(START);
  private final List<String> told = new CopyOnWriteArrayList<>();
  private final List<Runnable> deferred = new ArrayList<>();
  private final ExecutorService threads = Executors.newCachedThreadPool();

  private final PoolCache.Listener listener = new PoolCache.Listener() {
    @Override
    public void groupAdded(final String group) {
      PoolCacheTest.this.told.add("group:" + group);
    }

    @Override
    public void loaded(final String key, final String group, final Duration took) {
      PoolCacheTest.this.told.add("loaded:" + key + "@" + group + ":" + took.toMillis());
    }

    @Override
    public void closed(final String key, final PoolCache.Cause cause) {
      PoolCacheTest.this.told.add("closed:" + key + ":" + cause);
    }
  };

  @AfterEach
  void stopThreads() {
    this.threads.shutdownNow();
  }

  // ---- reuse and sharing

  @Test
  void aPoolIsCreatedOnceAndThenReused() {
    final PoolCache<Pool> cache = cache(150);
    final AtomicInteger creations = new AtomicInteger();
    final PoolCache.Loader<Pool> loader = placer -> {
      creations.incrementAndGet();
      placer.place("db1", 5);
      return new Pool("a");
    };

    final Pool first = cache.get("a", loader);
    final Pool second = cache.get("a", loader);

    assertSame(first, second);
    assertEquals(1, creations.get());
    assertEquals(1, cache.openPools());
    assertEquals(5, cache.weightOf("db1"));
  }

  @Test
  void everyKeyGetsAPoolOfItsOwn() {
    final PoolCache<Pool> cache = cache(150);

    final Pool a = cache.get("a", loading("db1", 5, "a"));
    final Pool b = cache.get("b", loading("db1", 5, "b"));

    assertNotSame(a, b);
    assertEquals(10, cache.weightOf("db1"));
  }

  @Test
  void concurrentRequestsForOneKeyShareASingleCreation() throws Exception {
    final PoolCache<Pool> cache = cache(150);
    final AtomicInteger creations = new AtomicInteger();
    final CountDownLatch release = new CountDownLatch(1);
    final PoolCache.Loader<Pool> slow = placer -> {
      creations.incrementAndGet();
      placer.place("db1", 5);
      await(release);
      return new Pool("a");
    };
    final List<CompletableFuture<Pool>> requests = new ArrayList<>();
    for (int i = 0; i < 16; i++) {
      requests.add(CompletableFuture.supplyAsync(() -> cache.get("a", slow), this.threads));
    }
    Thread.sleep(100);
    release.countDown();

    final Pool first = requests.get(0).get(5, TimeUnit.SECONDS);
    for (final CompletableFuture<Pool> request : requests) {
      assertSame(first, request.get(5, TimeUnit.SECONDS));
    }
    assertEquals(1, creations.get());
  }

  @Test
  void creatingOnePoolDoesNotHoldUpRequestsForOthers() throws Exception {
    final PoolCache<Pool> cache = cache(150);
    final CountDownLatch placed = new CountDownLatch(1);
    final CountDownLatch release = new CountDownLatch(1);
    final CompletableFuture<Pool> slowOne = CompletableFuture.supplyAsync(() -> cache.get("slow", placer -> {
      placer.place("db1", 5);
      placed.countDown();
      await(release);
      return new Pool("slow");
    }), this.threads);
    assertTrue(placed.await(5, TimeUnit.SECONDS));

    final Pool other = CompletableFuture.supplyAsync(() -> cache.get("other", loading("db2", 5, "other")), this.threads)
        .get(2, TimeUnit.SECONDS);

    assertEquals("other", other.name);
    assertFalse(slowOne.isDone());
    release.countDown();
    assertEquals("slow", slowOne.get(5, TimeUnit.SECONDS).name);
  }

  // ---- failures

  @Test
  void aFailedCreationIsNotKeptAndTheErrorReachesTheCaller() {
    final PoolCache<Pool> cache = cache(150);

    final IllegalStateException failure = assertThrows(IllegalStateException.class,
        () -> cache.get("a", placer -> {
          throw new IllegalStateException("db down");
        }));

    assertEquals("db down", failure.getMessage());
    assertEquals(0, cache.openPools());
    assertEquals("a", cache.get("a", loading("db1", 5, "a")).name);
  }

  @Test
  void everyoneWaitingForAFailedCreationSeesTheFailure() throws Exception {
    final PoolCache<Pool> cache = cache(150);
    final CountDownLatch entered = new CountDownLatch(1);
    final CountDownLatch release = new CountDownLatch(1);
    final PoolCache.Loader<Pool> failing = placer -> {
      entered.countDown();
      await(release);
      throw new IllegalStateException("db down");
    };
    final CompletableFuture<Pool> first = CompletableFuture.supplyAsync(() -> cache.get("a", failing), this.threads);
    assertTrue(entered.await(5, TimeUnit.SECONDS));
    final CompletableFuture<Pool> second = CompletableFuture.supplyAsync(() -> cache.get("a", failing), this.threads);
    Thread.sleep(100);
    release.countDown();

    assertEquals("db down", assertThrows(ExecutionException.class, () -> first.get(5, TimeUnit.SECONDS)).getCause().getMessage());
    assertEquals("db down", assertThrows(ExecutionException.class, () -> second.get(5, TimeUnit.SECONDS)).getCause().getMessage());
    assertEquals(0, cache.openPools());
  }

  @Test
  void aCreationThatFailsAfterTakingItsPlaceGivesTheRoomBack() {
    final PoolCache<Pool> cache = cache(150);

    assertThrows(IllegalStateException.class, () -> cache.get("a", placer -> {
      placer.place("db1", 5);
      throw new IllegalStateException("db down");
    }));

    assertEquals(0, cache.weightOf("db1"));
    assertEquals(0, cache.openPools());
  }

  @Test
  void aLoaderThatNeverPlacesItsPoolIsAnErrorAndThePoolIsClosed() {
    final PoolCache<Pool> cache = cache(150);
    final Pool made = new Pool("a");

    final IllegalStateException failure = assertThrows(IllegalStateException.class, () -> cache.get("a", placer -> made));

    assertTrue(failure.getMessage().contains("place"));
    assertTrue(made.closed);
    assertEquals(0, cache.openPools());
  }

  @Test
  void aPoolIsPlacedOnceOnly() {
    final PoolCache<Pool> cache = cache(150);

    assertThrows(IllegalStateException.class, () -> cache.get("a", placer -> {
      placer.place("db1", 5);
      placer.place("db1", 5);
      return new Pool("a");
    }));

    assertEquals(0, cache.weightOf("db1"));
  }

  @Test
  void aPoolThatCannotFitTheBudgetIsRefused() {
    final PoolCache<Pool> cache = cache(15);

    assertThrows(IllegalArgumentException.class, () -> cache.get("big", placer -> {
      placer.place("db1", 20);
      return new Pool("big");
    }));
    assertThrows(IllegalArgumentException.class, () -> cache.get("none", placer -> {
      placer.place("db1", 0);
      return new Pool("none");
    }));

    assertEquals(0, cache.weightOf("db1"));
    assertEquals(0, cache.openPools());
  }

  // ---- the budget

  @Test
  void aGroupNeverGrowsBeyondItsBudget() {
    final PoolCache<Pool> cache = cache(15);

    for (int i = 0; i < 10; i++) {
      cache.get("tenant-" + i, loading("db1", 5, "tenant-" + i));
      assertTrue(cache.weightOf("db1") <= 15);
      assertTrue(cache.openPools() <= 3);
    }

    assertEquals(3, cache.openPools());
  }

  @Test
  void theLeastRecentlyUsedPoolMakesRoomFirst() {
    final PoolCache<Pool> cache = cache(15);
    final Pool a = cache.get("a", loading("db1", 5, "a"));
    final Pool b = cache.get("b", loading("db1", 5, "b"));
    final Pool c = cache.get("c", loading("db1", 5, "c"));
    assertSame(a, cache.get("a", neverLoading()));

    cache.get("d", loading("db1", 5, "d"));

    assertTrue(b.closed);
    assertFalse(a.closed);
    assertFalse(c.closed);
    assertTrue(this.told.contains("closed:b:MAKING_ROOM"));
    assertSame(a, cache.get("a", neverLoading()));
    assertSame(c, cache.get("c", neverLoading()));
  }

  @Test
  void aPoolThatWasGivenUpIsCreatedAgainWhenAskedFor() {
    final PoolCache<Pool> cache = cache(10);
    final Pool a = cache.get("a", loading("db1", 5, "a"));
    cache.get("b", loading("db1", 5, "b"));
    cache.get("c", loading("db1", 5, "c"));

    final Pool again = cache.get("a", loading("db1", 5, "a-again"));

    assertTrue(a.closed);
    assertEquals("a-again", again.name);
    assertEquals(10, cache.weightOf("db1"));
  }

  @Test
  void aGroupsPoolsAreNeverGivenUpForAnotherGroup() {
    final PoolCache<Pool> cache = cache(10);
    final Pool a = cache.get("a", loading("db1", 5, "a"));
    final Pool b = cache.get("b", loading("db1", 5, "b"));
    final Pool c = cache.get("c", loading("db2", 5, "c"));

    cache.get("d", loading("db2", 5, "d"));
    cache.get("e", loading("db2", 5, "e"));

    assertTrue(c.closed);
    assertFalse(a.closed);
    assertFalse(b.closed);
    assertEquals(10, cache.weightOf("db1"));
    assertEquals(10, cache.weightOf("db2"));
  }

  @Test
  void aPoolStillBeingCreatedIsNeverGivenUpToMakeRoom() throws Exception {
    final PoolCache<Pool> cache = cache(10);
    final CountDownLatch placed = new CountDownLatch(2);
    final CountDownLatch release = new CountDownLatch(1);
    final List<CompletableFuture<Pool>> slow = new ArrayList<>();
    for (final String key : List.of("a", "b")) {
      slow.add(CompletableFuture.supplyAsync(() -> cache.get(key, placer -> {
        placer.place("db1", 5);
        placed.countDown();
        await(release);
        return new Pool(key);
      }), this.threads));
    }
    assertTrue(placed.await(5, TimeUnit.SECONDS));

    assertThrows(PoolCache.Full.class, () -> cache.get("c", loading("db1", 5, "c")));

    assertEquals(10, cache.weightOf("db1"));
    release.countDown();
    for (final CompletableFuture<Pool> request : slow) {
      request.get(5, TimeUnit.SECONDS);
    }
    assertEquals(2, cache.openPools());
    assertTrue(this.told.stream().noneMatch(entry -> entry.startsWith("closed:")));
  }

  @Test
  void connectionsAreSpokenForAsSoonAsAPoolIsPlaced() throws Exception {
    final PoolCache<Pool> cache = cache(150);
    final CountDownLatch placed = new CountDownLatch(1);
    final CountDownLatch release = new CountDownLatch(1);
    final CompletableFuture<Pool> request = CompletableFuture.supplyAsync(() -> cache.get("a", placer -> {
      placer.place("db1", 5);
      placed.countDown();
      await(release);
      return new Pool("a");
    }), this.threads);
    assertTrue(placed.await(5, TimeUnit.SECONDS));

    assertEquals(5, cache.weightOf("db1"));
    assertEquals(0, cache.openPools());
    release.countDown();
    request.get(5, TimeUnit.SECONDS);
    assertEquals(1, cache.openPools());
  }

  @Test
  void theBoundHoldsForFiveHundredTenantsOnThreeServers() {
    final PoolCache<Pool> cache = cache(150);
    final String[] servers = {"db1", "db2", "db3"};

    for (int i = 0; i < 500; i++) {
      cache.get("tenant-" + i, loading(servers[i % 3], 5, "tenant-" + i));
      for (final String server : servers) {
        assertTrue(cache.weightOf(server) <= 150);
      }
      assertTrue(cache.openPools() <= 90);
    }

    final long made = this.told.stream().filter(entry -> entry.startsWith("loaded:")).count();
    final long closed = this.told.stream().filter(entry -> entry.startsWith("closed:")).count();
    assertEquals(90, cache.openPools());
    assertEquals(500, made);
    assertEquals(made - closed, cache.openPools());
  }

  // ---- closing

  @Test
  void closingIsHandedToTheExecutorNotDoneOnTheCallersThread() {
    final PoolCache<Pool> cache = cacheWith(10, this.deferred::add, pool -> pool.closed = true);
    final Pool a = cache.get("a", loading("db1", 5, "a"));
    cache.get("b", loading("db1", 5, "b"));
    cache.get("c", loading("db1", 5, "c"));

    assertFalse(a.closed);
    assertEquals(1, this.deferred.size());
    this.deferred.forEach(Runnable::run);
    assertTrue(a.closed);
    assertTrue(this.told.contains("closed:a:MAKING_ROOM"));
  }

  @Test
  void aPoolThatFailsToCloseDoesNotKeepTheOthersOpen() {
    final PoolCache<Pool> cache = cacheWith(150, Runnable::run, pool -> {
      if (pool.name.equals("bad")) {
        throw new IllegalStateException("cannot close");
      }
      pool.closed = true;
    });
    cache.get("bad", loading("db1", 5, "bad"));
    final Pool good = cache.get("good", loading("db1", 5, "good"));

    cache.invalidate("bad");
    cache.invalidate("good");

    assertTrue(good.closed);
    assertEquals(List.of("closed:bad:INVALIDATED", "closed:good:INVALIDATED"),
        this.told.stream().filter(entry -> entry.startsWith("closed:")).toList());
  }

  @Test
  void closeAllClosesEveryPoolOnTheCallersThread() {
    final PoolCache<Pool> cache = cacheWith(150, this.deferred::add, pool -> pool.closed = true);
    final Pool a = cache.get("a", loading("db1", 5, "a"));
    final Pool b = cache.get("b", loading("db2", 5, "b"));

    cache.closeAll();

    assertTrue(a.closed);
    assertTrue(b.closed);
    assertTrue(this.deferred.isEmpty());
    assertEquals(0, cache.openPools());
    assertEquals(0, cache.weightOf("db1"));
    assertTrue(this.told.contains("closed:a:SHUTDOWN"));
  }

  // ---- invalidation

  @Test
  void invalidatingClosesThePoolAndTheNextRequestMakesAnother() {
    final PoolCache<Pool> cache = cache(150);
    final Pool first = cache.get("a", loading("db1", 5, "first"));

    cache.invalidate("a");
    final Pool second = cache.get("a", loading("db1", 5, "second"));

    assertTrue(first.closed);
    assertNotSame(first, second);
    assertEquals(5, cache.weightOf("db1"));
    assertTrue(this.told.contains("closed:a:INVALIDATED"));
  }

  @Test
  void invalidatingAKeyThatIsNotThereDoesNothing() {
    final PoolCache<Pool> cache = cache(150);

    cache.invalidate("nobody");

    assertTrue(this.told.isEmpty());
    assertEquals(0, cache.openPools());
  }

  @Test
  void invalidatingWhileAPoolIsBeingCreatedThrowsThatPoolAwayAndStartsAgain() throws Exception {
    final PoolCache<Pool> cache = cache(150);
    final CountDownLatch placed = new CountDownLatch(1);
    final CountDownLatch release = new CountDownLatch(1);
    final AtomicInteger attempts = new AtomicInteger();
    final List<Pool> made = new CopyOnWriteArrayList<>();
    final PoolCache.Loader<Pool> loader = placer -> {
      final int attempt = attempts.incrementAndGet();
      placer.place("db1", 5);
      if (attempt == 1) {
        placed.countDown();
        await(release);
      }
      final Pool pool = new Pool("attempt-" + attempt);
      made.add(pool);
      return pool;
    };
    final CompletableFuture<Pool> request = CompletableFuture.supplyAsync(() -> cache.get("a", loader), this.threads);
    assertTrue(placed.await(5, TimeUnit.SECONDS));

    cache.invalidate("a");
    release.countDown();
    final Pool result = request.get(5, TimeUnit.SECONDS);

    assertEquals("attempt-2", result.name);
    assertTrue(made.get(0).closed);
    assertFalse(result.closed);
    assertEquals(5, cache.weightOf("db1"));
    assertEquals(1, cache.openPools());
    assertTrue(this.told.contains("closed:a:INVALIDATED"));
  }

  @Test
  void invalidatingBeforeThePoolIsPlacedStopsTheCreationEarly() throws Exception {
    final PoolCache<Pool> cache = cache(150);
    final CountDownLatch entered = new CountDownLatch(1);
    final CountDownLatch release = new CountDownLatch(1);
    final AtomicInteger attempts = new AtomicInteger();
    final List<Pool> made = new CopyOnWriteArrayList<>();
    final PoolCache.Loader<Pool> loader = placer -> {
      final int attempt = attempts.incrementAndGet();
      if (attempt == 1) {
        entered.countDown();
        await(release);
      }
      placer.place("db1", 5);
      final Pool pool = new Pool("attempt-" + attempt);
      made.add(pool);
      return pool;
    };
    final CompletableFuture<Pool> request = CompletableFuture.supplyAsync(() -> cache.get("a", loader), this.threads);
    assertTrue(entered.await(5, TimeUnit.SECONDS));

    cache.invalidate("a");
    release.countDown();
    final Pool result = request.get(5, TimeUnit.SECONDS);

    assertEquals("attempt-2", result.name);
    assertEquals(1, made.size());
    assertEquals(5, cache.weightOf("db1"));
    assertEquals(1, cache.openPools());
  }

  // ---- idle pools

  @Test
  void aPoolIdleForLongerThanTheTimeoutIsClosedAndATouchedOneIsNot() {
    final PoolCache<Pool> cache = cache(150);
    final Pool a = cache.get("a", loading("db1", 5, "a"));
    final Pool b = cache.get("b", loading("db1", 5, "b"));
    this.clock.advance(Duration.ofMinutes(6));
    cache.get("a", neverLoading());
    this.clock.advance(Duration.ofMinutes(5));

    final int closed = cache.sweepIdle();

    assertEquals(1, closed);
    assertTrue(b.closed);
    assertFalse(a.closed);
    assertTrue(this.told.contains("closed:b:IDLE"));
    assertEquals(1, cache.openPools());
    assertEquals(5, cache.weightOf("db1"));
  }

  @Test
  void aPoolIdleForExactlyTheTimeoutIsClosed() {
    final PoolCache<Pool> cache = cache(150);
    final Pool a = cache.get("a", loading("db1", 5, "a"));
    this.clock.advance(Duration.ofMinutes(10).minusMillis(1));
    assertEquals(0, cache.sweepIdle());
    assertFalse(a.closed);

    this.clock.advance(Duration.ofMillis(1));

    assertEquals(1, cache.sweepIdle());
    assertTrue(a.closed);
  }

  @Test
  void aPoolStillBeingCreatedIsNotSweptAsIdle() throws Exception {
    final PoolCache<Pool> cache = cache(150);
    final CountDownLatch placed = new CountDownLatch(1);
    final CountDownLatch release = new CountDownLatch(1);
    final CompletableFuture<Pool> request = CompletableFuture.supplyAsync(() -> cache.get("a", placer -> {
      placer.place("db1", 5);
      placed.countDown();
      await(release);
      return new Pool("a");
    }), this.threads);
    assertTrue(placed.await(5, TimeUnit.SECONDS));
    this.clock.advance(Duration.ofHours(1));

    assertEquals(0, cache.sweepIdle());

    release.countDown();
    assertFalse(request.get(5, TimeUnit.SECONDS).closed);
  }

  // ---- what the listener hears

  @Test
  void aNewGroupIsAnnouncedOnlyOnce() {
    final PoolCache<Pool> cache = cache(150);

    cache.get("a", loading("db1", 5, "a"));
    cache.get("b", loading("db1", 5, "b"));
    cache.get("c", loading("db2", 5, "c"));

    assertEquals(List.of("group:db1", "group:db2"),
        this.told.stream().filter(entry -> entry.startsWith("group:")).toList());
  }

  @Test
  void theTimeItTookToCreateAPoolIsReported() {
    final PoolCache<Pool> cache = cache(150);

    cache.get("a", placer -> {
      placer.place("db1", 5);
      this.clock.advance(Duration.ofMillis(250));
      return new Pool("a");
    });

    assertTrue(this.told.contains("loaded:a@db1:250"));
  }

  @Test
  void theSettingsAreChecked() {
    assertThrows(IllegalArgumentException.class, () -> cache(0));
    assertThrows(IllegalArgumentException.class, () ->
        new PoolCache<Pool>(10, Duration.ZERO, this.clock, Runnable::run, pool -> { }, this.listener));
  }

  // ---- helpers

  private PoolCache<Pool> cache(final int budget) {
    return cacheWith(budget, Runnable::run, pool -> pool.closed = true);
  }

  private PoolCache<Pool> cacheWith(final int budget, final Executor closer, final Consumer<Pool> closeAction) {
    return new PoolCache<>(budget, Duration.ofMinutes(10), this.clock, closer, closeAction, this.listener);
  }

  private static PoolCache.Loader<Pool> loading(final String group, final int weight, final String name) {
    return placer -> {
      placer.place(group, weight);
      return new Pool(name);
    };
  }

  private static PoolCache.Loader<Pool> neverLoading() {
    return placer -> {
      throw new AssertionError("a pool that is cached must be reused");
    };
  }

  private static void await(final CountDownLatch latch) {
    try {
      if (!latch.await(10, TimeUnit.SECONDS)) {
        throw new IllegalStateException("The latch was never released");
      }
    } catch (final InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }
}
