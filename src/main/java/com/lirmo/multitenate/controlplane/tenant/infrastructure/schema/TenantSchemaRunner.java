package com.lirmo.multitenate.controlplane.tenant.infrastructure.schema;

import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.MigrateTenantSchemasUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Starts the migrator once the application is up and then every minute, which is also how a failed tenant gets its
 * retries (the migrator itself decides whether a failed tenant is due). Both only start a background run: the
 * scheduler has a single thread and must stay free.
 */
@Component
@RequiredArgsConstructor
public class TenantSchemaRunner {

  private final MigrateTenantSchemasUseCase migrator;
  private final TenantSchemaProperties properties;

  @EventListener(ApplicationReadyEvent.class)
  public void migrateAtStartup() {
    if (this.properties.autoMigrate()) {
      this.migrator.startInBackground();
    }
  }

  @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT1M")
  public void retryPending() {
    if (this.properties.autoMigrate()) {
      this.migrator.startInBackground();
    }
  }
}
