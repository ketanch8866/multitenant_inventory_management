package com.lirmo.multitenate.testsupport;

import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantPoolMetrics;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.IntSupplier;

public final class RecordingPoolMetrics implements TenantPoolMetrics {

  public final List<IntSupplier> openPoolReaders = new CopyOnWriteArrayList<>();
  public final Map<String, IntSupplier> shards = new ConcurrentHashMap<>();
  public final List<Duration> loads = new CopyOnWriteArrayList<>();
  public final List<String> closures = new CopyOnWriteArrayList<>();

  @Override
  public void watchOpenPools(final IntSupplier open) {
    this.openPoolReaders.add(open);
  }

  @Override
  public void watchShard(final String shard, final IntSupplier reservedConnections) {
    this.shards.put(shard, reservedConnections);
  }

  @Override
  public void loaded(final Duration took) {
    this.loads.add(took);
  }

  @Override
  public void closed(final String cause) {
    this.closures.add(cause);
  }
}
