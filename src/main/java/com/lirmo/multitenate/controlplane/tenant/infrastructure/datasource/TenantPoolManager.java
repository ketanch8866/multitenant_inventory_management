package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantPoolsBusyException;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantConnectionCache;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/**
 * The pools of the tenants this instance is serving. A pool is made on a tenant's first request, kept while the tenant
 * is active, and dropped after sitting idle or to make room for another on the same database server, so the number of
 * connections to a server stays within its budget however many tenants come and go.
 */
@Component
@Slf4j
public class TenantPoolManager implements TenantConnectionCache {

  private final PoolCache<TenantPool> pools;
  private final PoolFactory factory;
  private final int poolSize;

  public TenantPoolManager(
      final TenantPoolProperties properties, final TenantPoolCacheProperties cache, final PoolFactory factory,
      final TenantPoolMetrics metrics, final Clock clock, @Qualifier("tenantPoolCloser") final Executor closer) {
    this.poolSize = properties.maxPoolSizePerTenant();
    if (cache.connectionBudgetPerShard() < this.poolSize) {
      throw new IllegalArgumentException("The connection budget per server (" + cache.connectionBudgetPerShard()
          + ") must hold at least one tenant's pool (" + this.poolSize + ")");
    }
    this.factory = factory;
    this.pools = new PoolCache<>(cache.connectionBudgetPerShard(), cache.idleTimeout(), clock, closer,
        TenantPool::close, new Observer(metrics));
    metrics.watchOpenPools(this::openPools);
  }

  /**
   * The tenant's pool. Only the first request for a tenant calls {@code infoSupplier}, which looks the tenant up and
   * decides whether it may connect at all; what it throws reaches the caller as it is, and nothing is kept.
   */
  public TenantPool pool(final String tenantId, final Supplier<TenantConnectionInfo> infoSupplier) {
    try {
      return this.pools.get(tenantId, placer -> {
        final TenantConnectionInfo info = infoSupplier.get();
        placer.place(shardOf(info), this.poolSize);
        return this.factory.create(tenantId, info);
      });
    } catch (final PoolCache.Full full) {
      log.warn("No connection of the tenant's database server is free for a new pool - tenantId: {}", tenantId);
      throw new TenantPoolsBusyException();
    }
  }

  @Override
  public void evict(final String tenantId) {
    this.pools.invalidate(tenantId);
  }

  public int sweepIdle() {
    final int closed = this.pools.sweepIdle();
    if (closed > 0) {
      log.info("Closed {} idle tenant connection pools (open pools now: {})", closed, openPools());
    }
    return closed;
  }

  public int openPools() {
    return this.pools.openPools();
  }

  @PreDestroy
  void shutdown() {
    this.pools.closeAll();
  }

  private static String shardOf(final TenantConnectionInfo info) {
    return info.host() + ":" + info.port();
  }

  private final class Observer implements PoolCache.Listener {
    private final TenantPoolMetrics metrics;

    Observer(final TenantPoolMetrics metrics) {
      this.metrics = metrics;
    }

    @Override
    public void groupAdded(final String group) {
      this.metrics.watchShard(group, () -> TenantPoolManager.this.pools.weightOf(group));
    }

    @Override
    public void loaded(final String key, final String group, final Duration took) {
      this.metrics.loaded(took);
      log.info("Created connection pool for tenant [{}] on [{}] in {} ms (open pools now: {})",
          key, group, took.toMillis(), openPools());
    }

    @Override
    public void closed(final String key, final PoolCache.Cause cause) {
      this.metrics.closed(cause.name());
      log.info("Closed connection pool of tenant [{}] ({})", key, cause);
    }
  }
}
