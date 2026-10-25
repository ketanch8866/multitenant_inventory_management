package com.lirmo.multitenate.controlplane.authentication.infrastructure.ratelimit;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
@Slf4j
public class InMemoryLoginRateLimiter {

  private static final int MAX_ATTEMPTS = 5;
  private static final Duration WINDOW = Duration.ofMinutes(1);
  private static final Duration ENTRY_TTL = Duration.ofMinutes(10); // stale-entry cleanup horizon

  private final Map<String, Window> windows = new ConcurrentHashMap<>();

  /**
   * @return true if this request is allowed to proceed, false if the key has hit the limit for the current window.
   */
  public boolean tryAcquire(final String key) {
    final Instant now = Instant.now();
    final Window window = this.windows.compute(key, (k, existing) -> {
      if (existing == null || existing.isExpired(now)) {
        return new Window(now);
      }
      existing.increment();
      return existing;
    });
    final boolean allowed = window.count.get() <= MAX_ATTEMPTS;
    if (!allowed) {
      log.warn("Rate limit exceeded for key [{}] - {} attempts in the last {}s", key, window.count.get(), WINDOW.toSeconds());
    }
    return allowed;
  }

  public long secondsUntilWindowReset(final String key) {
    final Window window = this.windows.get(key);
    if (window == null) {
      return 0;
    }
    final Instant resetAt = window.windowStart.plus(WINDOW);
    return Math.max(0, Duration.between(Instant.now(), resetAt).toSeconds());
  }

  @Scheduled(fixedDelay = 300_000)
    // every 5 minutes
  void evictStaleEntries() {
    final Instant now = Instant.now();
    final int before = this.windows.size();
    this.windows.entrySet().removeIf(entry -> now.isAfter(entry.getValue().windowStart.plus(ENTRY_TTL)));
    final int removed = before - this.windows.size();
    if (removed > 0) {
      log.debug("Rate limiter cleanup: evicted {} stale entries, {} remaining", removed, this.windows.size());
    }
  }

  private static final class Window {
    private final Instant windowStart;
    private final AtomicInteger count = new AtomicInteger(1);

    private Window(final Instant windowStart) {
      this.windowStart = windowStart;
    }

    private boolean isExpired(final Instant now) {
      return now.isAfter(this.windowStart.plus(WINDOW));
    }

    private void increment() {
      this.count.incrementAndGet();
    }
  }
}