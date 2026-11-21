package com.lirmo.multitenate.controlplane.tenant.domain.port.out;

import java.time.Duration;

public interface SchemaMigrationMetrics {

  void runStarted(int dueTenants);

  void migrated(Duration took);

  void failed(Duration took);

  void skippedLocked();
}
