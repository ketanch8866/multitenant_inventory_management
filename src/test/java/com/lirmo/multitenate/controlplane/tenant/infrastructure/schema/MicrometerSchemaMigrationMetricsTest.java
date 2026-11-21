package com.lirmo.multitenate.controlplane.tenant.infrastructure.schema;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MicrometerSchemaMigrationMetricsTest {

  private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
  private final MicrometerSchemaMigrationMetrics metrics = new MicrometerSchemaMigrationMetrics(this.registry);

  @Test
  void theDueGaugeShowsTheTenantsOfTheLatestRun() {
    this.metrics.runStarted(7);
    assertEquals(7.0, this.registry.find("tenant.schema.due").gauge().value(), 0.0001);

    this.metrics.runStarted(0);
    assertEquals(0.0, this.registry.find("tenant.schema.due").gauge().value(), 0.0001);
  }

  @Test
  void migrationsAndFailuresAreTimedUnderTheirOwnResultTag() {
    this.metrics.migrated(Duration.ofMillis(5));
    this.metrics.migrated(Duration.ofMillis(7));
    this.metrics.failed(Duration.ofMillis(9));

    assertEquals(2L, this.registry.find("tenant.schema.migration").tag("result", "migrated").timer().count());
    assertEquals(1L, this.registry.find("tenant.schema.migration").tag("result", "failed").timer().count());
  }

  @Test
  void lockedSkipsAreCountedSeparately() {
    this.metrics.skippedLocked();
    this.metrics.skippedLocked();

    assertEquals(2.0,
        this.registry.find("tenant.schema.migration.skipped").tag("reason", "locked").counter().count(), 0.0001);
  }
}
