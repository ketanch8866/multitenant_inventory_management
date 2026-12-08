package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import lombok.extern.slf4j.Slf4j;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;

/**
 * A bounded cache of connection pools, grouped by the server they connect to. Every group has a budget in connections:
 * a pool that would not fit pushes out the group's least recently used pools first, so the budget is never exceeded.
 * Creating a pool never happens under the lock. Requests for the same key share one creation, and requests for other
 * keys carry on meanwhile. Closing is handed to an executor, so a slow close never delays a request.
 */
@Slf4j
public final class PoolCache<P> {

  public enum Cause {
    MAKING_ROOM,
    IDLE,
    INVALIDATED,
    SHUTDOWN
  }

  /** What happens inside the cache, for metrics and logs. Called outside the lock. */
  public interface Listener {
    void groupAdded(String group);

    void loaded(String key, String group, Duration took);

    void closed(String key, Cause cause);
  }

  /** Given to a loader so it can say which group the new pool belongs to once it knows, and make room there. */
  public interface Placer {
    void place(String group, int weight);
  }

  @FunctionalInterface
  public interface Loader<P> {
    P load(Placer placer);
  }

  /** Nothing in the group can be given up, because every pool in it is still being created. */
  public static final class Full extends RuntimeException {
    Full(final String group, final int budget) {
      super("Every connection of group '" + group + "' (budget " + budget + ") is spoken for by pools still being created");
    }
  }

  /** Marks a creation that was overtaken by an invalidation: whoever waited for it asks again. */
  private static final class StaleLoad extends RuntimeException {
    StaleLoad() {
      super("The pool was invalidated while it was being created", null, false, false);
    }
  }

  private static final int MAX_ATTEMPTS = 3;

  private final ReentrantLock lock = new ReentrantLock();
  private final Map<String, Entry<P>> entries = new HashMap<>();
  private final Map<String, Group<P>> groups = new HashMap<>();
  private final int budget;
  private final Duration idleTimeout;
  private final Clock clock;
  private final Executor closer;
  private final Consumer<P> closeAction;
  private final Listener listener;

  public PoolCache(
      final int budget, final Duration idleTimeout, final Clock clock, final Executor closer,
      final Consumer<P> closeAction, final Listener listener) {
    if (budget < 1) {
      throw new IllegalArgumentException("The budget must be at least one connection");
    }
    if (idleTimeout.isZero() || idleTimeout.isNegative()) {
      throw new IllegalArgumentException("The idle timeout must be longer than zero");
    }
    this.budget = budget;
    this.idleTimeout = idleTimeout;
    this.clock = clock;
    this.closer = closer;
    this.closeAction = closeAction;
    this.listener = listener;
  }

  public P get(final String key, final Loader<P> loader) {
    for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
      final Claim<P> claim = claim(key);
      if (claim.mustLoad()) {
        load(claim.entry(), loader);
      }
      try {
        return claim.entry().future.join();
      } catch (final CompletionException e) {
        if (!(e.getCause() instanceof StaleLoad)) {
          throw rethrow(e);
        }
      }
    }
    throw new IllegalStateException(
        "A pool for " + key + " was invalidated while being created, " + MAX_ATTEMPTS + " times in a row");
  }

  public void invalidate(final String key) {
    final Entry<P> removed;
    this.lock.lock();
    try {
      removed = this.entries.remove(key);
      if (removed == null) {
        return;
      }
      if (removed.group != null) {
        this.groups.get(removed.group).remove(removed);
      }
      if (!removed.loaded) {
        removed.discarded = true;
      }
    } finally {
      this.lock.unlock();
    }
    if (removed.loaded) {
      closeAsync(key, removed.pool, Cause.INVALIDATED);
    }
  }

  /** Closes the pools nobody has used for the idle timeout. Returns how many. */
  public int sweepIdle() {
    final Instant cutoff = this.clock.instant().minus(this.idleTimeout);
    final List<Entry<P>> idle = new ArrayList<>();
    this.lock.lock();
    try {
      for (final Entry<P> entry : this.entries.values()) {
        if (entry.loaded && !entry.lastAccess.isAfter(cutoff)) {
          idle.add(entry);
        }
      }
      for (final Entry<P> entry : idle) {
        this.entries.remove(entry.key);
        this.groups.get(entry.group).remove(entry);
      }
    } finally {
      this.lock.unlock();
    }
    idle.forEach(entry -> closeAsync(entry.key, entry.pool, Cause.IDLE));
    return idle.size();
  }

  /** Closes every pool on the calling thread: for shutdown, when nothing may be left running. */
  public void closeAll() {
    final List<Entry<P>> loaded = new ArrayList<>();
    this.lock.lock();
    try {
      for (final Entry<P> entry : this.entries.values()) {
        if (entry.loaded) {
          loaded.add(entry);
        } else {
          entry.discarded = true;
        }
      }
      this.entries.clear();
      this.groups.values().forEach(Group::clear);
    } finally {
      this.lock.unlock();
    }
    loaded.forEach(entry -> closeNow(entry.key, entry.pool, Cause.SHUTDOWN));
  }

  public int openPools() {
    this.lock.lock();
    try {
      return (int) this.entries.values().stream().filter(entry -> entry.loaded).count();
    } finally {
      this.lock.unlock();
    }
  }

  /** The connections spoken for in a group, pools still being created included. */
  public int weightOf(final String group) {
    this.lock.lock();
    try {
      final Group<P> found = this.groups.get(group);
      return found == null ? 0 : found.weight;
    } finally {
      this.lock.unlock();
    }
  }

  private Claim<P> claim(final String key) {
    this.lock.lock();
    try {
      final Entry<P> existing = this.entries.get(key);
      if (existing != null) {
        existing.lastAccess = this.clock.instant();
        if (existing.loaded) {
          this.groups.get(existing.group).touch(existing);
        }
        return new Claim<>(existing, false);
      }
      final Entry<P> created = new Entry<>(key, this.clock.instant());
      this.entries.put(key, created);
      return new Claim<>(created, true);
    } finally {
      this.lock.unlock();
    }
  }

  private void load(final Entry<P> entry, final Loader<P> loader) {
    final Instant started = this.clock.instant();
    final P pool;
    try {
      pool = loader.load((group, weight) -> place(entry, group, weight));
    } catch (final RuntimeException | Error e) {
      fail(entry, e);
      return;
    }
    finish(entry, pool, Duration.between(started, this.clock.instant()));
  }

  private void place(final Entry<P> entry, final String groupName, final int weight) {
    if (weight < 1 || weight > this.budget) {
      throw new IllegalArgumentException("A pool of " + weight + " connections does not fit a budget of " + this.budget);
    }
    final List<Entry<P>> victims;
    final boolean newGroup;
    this.lock.lock();
    try {
      if (entry.discarded) {
        throw new StaleLoad();
      }
      if (entry.group != null) {
        throw new IllegalStateException("A pool is placed once");
      }
      newGroup = !this.groups.containsKey(groupName);
      final Group<P> group = this.groups.computeIfAbsent(groupName, name -> new Group<>(name, this.budget));
      victims = group.makeRoomFor(weight);
      victims.forEach(victim -> this.entries.remove(victim.key));
      group.add(entry, weight);
    } finally {
      this.lock.unlock();
    }
    if (newGroup) {
      this.listener.groupAdded(groupName);
    }
    victims.forEach(victim -> closeAsync(victim.key, victim.pool, Cause.MAKING_ROOM));
  }

  private void finish(final Entry<P> entry, final P pool, final Duration took) {
    final boolean placed;
    final boolean stale;
    this.lock.lock();
    try {
      placed = entry.group != null;
      stale = entry.discarded;
      if (placed && !stale) {
        entry.pool = pool;
        entry.loaded = true;
        entry.lastAccess = this.clock.instant();
      }
    } finally {
      this.lock.unlock();
    }
    if (!placed) {
      closeAsync(entry.key, pool, Cause.INVALIDATED);
      fail(entry, new IllegalStateException("A loader must place its pool before it returns it"));
    } else if (stale) {
      closeAsync(entry.key, pool, Cause.INVALIDATED);
      entry.future.completeExceptionally(new StaleLoad());
    } else {
      this.listener.loaded(entry.key, entry.group, took);
      entry.future.complete(pool);
    }
  }

  private void fail(final Entry<P> entry, final Throwable error) {
    this.lock.lock();
    try {
      if (this.entries.get(entry.key) == entry) {
        this.entries.remove(entry.key);
        if (entry.group != null) {
          this.groups.get(entry.group).remove(entry);
        }
      }
    } finally {
      this.lock.unlock();
    }
    entry.future.completeExceptionally(error);
  }

  private void closeAsync(final String key, final P pool, final Cause cause) {
    this.closer.execute(() -> closeNow(key, pool, cause));
  }

  private void closeNow(final String key, final P pool, final Cause cause) {
    try {
      this.closeAction.accept(pool);
    } catch (final RuntimeException e) {
      log.warn("Closing the pool of [{}] failed", key, e);
    }
    this.listener.closed(key, cause);
  }

  private static RuntimeException rethrow(final CompletionException e) {
    final Throwable cause = e.getCause();
    if (cause instanceof RuntimeException runtime) {
      return runtime;
    }
    if (cause instanceof Error error) {
      throw error;
    }
    return e;
  }

  private record Claim<P>(Entry<P> entry, boolean mustLoad) {
  }

  private static final class Entry<P> {
    private final String key;
    private final CompletableFuture<P> future = new CompletableFuture<>();
    private String group;
    private int weight;
    private Instant lastAccess;
    private boolean loaded;
    private boolean discarded;
    private P pool;

    Entry(final String key, final Instant now) {
      this.key = key;
      this.lastAccess = now;
    }
  }

  /** The pools of one server, least recently used first. */
  private static final class Group<P> {
    private final String name;
    private final int budget;
    private final LinkedHashMap<String, Entry<P>> leastRecentlyUsedFirst = new LinkedHashMap<>(16, 0.75f, true);
    private int weight;

    Group(final String name, final int budget) {
      this.name = name;
      this.budget = budget;
    }

    /** The pools to give up so that {@code needed} more connections fit; none is touched unless enough can be. */
    List<Entry<P>> makeRoomFor(final int needed) {
      int free = this.budget - this.weight;
      final List<Entry<P>> victims = new ArrayList<>();
      for (final Entry<P> candidate : this.leastRecentlyUsedFirst.values()) {
        if (free >= needed) {
          break;
        }
        if (candidate.loaded) {
          victims.add(candidate);
          free += candidate.weight;
        }
      }
      if (free < needed) {
        throw new Full(this.name, this.budget);
      }
      victims.forEach(this::remove);
      return victims;
    }

    void add(final Entry<P> entry, final int entryWeight) {
      entry.group = this.name;
      entry.weight = entryWeight;
      this.leastRecentlyUsedFirst.put(entry.key, entry);
      this.weight += entryWeight;
    }

    void touch(final Entry<P> entry) {
      this.leastRecentlyUsedFirst.get(entry.key);
    }

    void remove(final Entry<P> entry) {
      if (this.leastRecentlyUsedFirst.remove(entry.key) == entry) {
        this.weight -= entry.weight;
      }
    }

    void clear() {
      this.leastRecentlyUsedFirst.clear();
      this.weight = 0;
    }
  }
}
