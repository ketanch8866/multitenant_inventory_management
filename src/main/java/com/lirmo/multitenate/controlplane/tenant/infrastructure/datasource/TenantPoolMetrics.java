package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import java.time.Duration;
import java.util.function.IntSupplier;

public interface TenantPoolMetrics {

  void watchOpenPools(IntSupplier open);

  /** One database server, as it first appears: how many of its connections are spoken for. */
  void watchShard(String shard, IntSupplier reservedConnections);

  void loaded(Duration took);

  void closed(String cause);
}
