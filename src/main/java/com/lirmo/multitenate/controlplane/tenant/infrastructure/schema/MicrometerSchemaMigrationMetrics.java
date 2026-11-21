package com.lirmo.multitenate.controlplane.tenant.infrastructure.schema;

import com.lirmo.multitenate.controlplane.tenant.domain.port.out.SchemaMigrationMetrics;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

/** No tenant ids in tags: a tag per tenant would grow without bound. */
@Component
public class MicrometerSchemaMigrationMetrics implements SchemaMigrationMetrics {

  private final MeterRegistry registry;
  private final AtomicInteger due = new AtomicInteger();

  public MicrometerSchemaMigrationMetrics(final MeterRegistry registry) {
    this.registry = registry;
    Gauge.builder("tenant.schema.due", this.due, AtomicInteger::get).register(registry);
  }

  @Override
  public void runStarted(final int dueTenants) {
    this.due.set(dueTenants);
  }

  @Override
  public void migrated(final Duration took) {
    timer("migrated").record(took);
  }

  @Override
  public void failed(final Duration took) {
    timer("failed").record(took);
  }

  @Override
  public void skippedLocked() {
    Counter.builder("tenant.schema.migration.skipped").tag("reason", "locked").register(this.registry).increment();
  }

  private Timer timer(final String result) {
    return Timer.builder("tenant.schema.migration").tag("result", result).register(this.registry);
  }
}
