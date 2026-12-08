package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.IntSupplier;

/**
 * Pool numbers per database server (about as many series as there are servers) and in total, never per tenant: a
 * series per tenant would be thousands. A gauge only weakly references what it reads, so the suppliers are kept here.
 */
@Component
public class MicrometerTenantPoolMetrics implements TenantPoolMetrics {

  private final MeterRegistry registry;
  private final Timer loads;
  private final List<IntSupplier> readers = new CopyOnWriteArrayList<>();

  public MicrometerTenantPoolMetrics(final MeterRegistry registry) {
    this.registry = registry;
    this.loads = Timer.builder("tenant.pool.load").description("Time to create a tenant's connection pool").register(registry);
  }

  @Override
  public void watchOpenPools(final IntSupplier open) {
    this.readers.add(open);
    Gauge.builder("tenant.pools.open", open, IntSupplier::getAsInt).register(this.registry);
  }

  @Override
  public void watchShard(final String shard, final IntSupplier reservedConnections) {
    this.readers.add(reservedConnections);
    Gauge.builder("tenant.pools.connections.reserved", reservedConnections, IntSupplier::getAsInt)
        .tag("shard", shard)
        .register(this.registry);
  }

  @Override
  public void loaded(final Duration took) {
    this.loads.record(took);
  }

  @Override
  public void closed(final String cause) {
    Counter.builder("tenant.pool.closed").tag("cause", cause).register(this.registry).increment();
  }
}
