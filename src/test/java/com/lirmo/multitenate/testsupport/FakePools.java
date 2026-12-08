package com.lirmo.multitenate.testsupport;

import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantDbCredentials;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.PoolFactory;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantConnectionInfo;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantPool;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Pools that cost nothing: they remember how they were made and used, and never touch a database.
 */
public final class FakePools implements PoolFactory {

  /**
   * Entries look like "tenant-1@db1:5432".
   */
  public final List<String> created = new CopyOnWriteArrayList<>();
  private final List<FakePool> pools = new CopyOnWriteArrayList<>();
  /**
   * When set, making a pool fails with this.
   */
  public volatile RuntimeException failWith;
  /**
   * When set, making a pool waits here: a creation that stays in progress.
   */
  public volatile CountDownLatch gate;

  private static void await(final CountDownLatch latch) {
    try {
      if (!latch.await(10, TimeUnit.SECONDS)) {
        throw new IllegalStateException("The gate was never opened");
      }
    } catch (final InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }

  private static Connection connectionOf(final String owner) {
    return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(), new Class<?>[]{Connection.class},
        (proxy, method, args) -> switch (method.getName()) {
          case "hashCode" -> System.identityHashCode(proxy);
          case "equals" -> proxy == args[0];
          case "toString" -> "connection of " + owner;
          default -> throw new UnsupportedOperationException(method.getName());
        });
  }

  @Override
  public TenantPool create(final String tenantId, final TenantConnectionInfo info) {
    if (this.failWith != null) {
      throw this.failWith;
    }
    final CountDownLatch waitFor = this.gate;
    if (waitFor != null) {
      await(waitFor);
    }
    final FakePool pool = new FakePool(tenantId, info.credentials());
    this.created.add(tenantId + "@" + info.host() + ":" + info.port());
    this.pools.add(pool);
    return pool;
  }

  /**
   * The newest pool made for the tenant.
   */
  public FakePool poolOf(final String tenantId) {
    for (int i = this.pools.size() - 1; i >= 0; i--) {
      if (this.pools.get(i).tenantId.equals(tenantId)) {
        return this.pools.get(i);
      }
    }
    throw new AssertionError("No pool was made for " + tenantId);
  }

  public long open() {
    return this.pools.stream().filter(pool -> !pool.closed).count();
  }

  public static final class FakePool implements TenantPool {
    public final String tenantId;
    public final TenantDbCredentials credentials;
    public final AtomicInteger connectionsHanded = new AtomicInteger();
    public volatile boolean closed;
    /**
     * The next connection attempt fails with this.
     */
    public volatile SQLException failNext;
    /**
     * Runs once, just before the next connection attempt: lets a test change things under the request.
     */
    public volatile Runnable beforeConnecting;

    FakePool(final String tenantId, final TenantDbCredentials credentials) {
      this.tenantId = tenantId;
      this.credentials = credentials;
    }

    @Override
    public Connection getConnection() throws SQLException {
      final Runnable hook = this.beforeConnecting;
      if (hook != null) {
        this.beforeConnecting = null;
        hook.run();
      }
      if (this.closed) {
        throw new SQLException("The pool of " + this.tenantId + " has been closed");
      }
      final SQLException failure = this.failNext;
      if (failure != null) {
        this.failNext = null;
        throw failure;
      }
      this.connectionsHanded.incrementAndGet();
      return connectionOf(this.tenantId);
    }

    @Override
    public boolean isClosed() {
      return this.closed;
    }

    @Override
    public void close() {
      this.closed = true;
    }
  }
}
