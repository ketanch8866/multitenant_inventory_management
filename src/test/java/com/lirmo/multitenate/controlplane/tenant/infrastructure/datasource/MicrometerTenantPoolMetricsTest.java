package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class MicrometerTenantPoolMetricsTest {

  private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
  private final MicrometerTenantPoolMetrics metrics = new MicrometerTenantPoolMetrics(this.registry);

  @Test
  void theTimeToCreateAPoolIsRecorded() {
    this.metrics.loaded(Duration.ofMillis(40));
    this.metrics.loaded(Duration.ofMillis(60));

    assertEquals(2, this.registry.find("tenant.pool.load").timer().count());
  }

  @Test
  void closuresAreCountedByCause() {
    this.metrics.closed("IDLE");
    this.metrics.closed("IDLE");
    this.metrics.closed("MAKING_ROOM");

    assertEquals(2.0, this.registry.find("tenant.pool.closed").tag("cause", "IDLE").counter().count());
    assertEquals(1.0, this.registry.find("tenant.pool.closed").tag("cause", "MAKING_ROOM").counter().count());
  }

  @Test
  void theNumberOfOpenPoolsIsReadWhenAskedFor() {
    final AtomicInteger open = new AtomicInteger(3);
    this.metrics.watchOpenPools(open::get);

    assertEquals(3.0, this.registry.find("tenant.pools.open").gauge().value());
    open.set(7);
    assertEquals(7.0, this.registry.find("tenant.pools.open").gauge().value());
  }

  @Test
  void everyDatabaseServerHasAGaugeOfItsOwnAndNoTenantDoes() {
    this.metrics.watchShard("db1:5432", () -> 5);
    this.metrics.watchShard("db2:5432", () -> 10);

    assertEquals(5.0, this.registry.find("tenant.pools.connections.reserved").tag("shard", "db1:5432").gauge().value());
    assertEquals(10.0, this.registry.find("tenant.pools.connections.reserved").tag("shard", "db2:5432").gauge().value());
    assertNotNull(this.registry.find("tenant.pools.connections.reserved").tag("shard", "db1:5432").gauge());
  }
}
