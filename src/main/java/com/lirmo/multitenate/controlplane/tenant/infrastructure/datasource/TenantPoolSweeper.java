package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TenantPoolSweeper {

  private final TenantPoolManager pools;

  @Scheduled(
      initialDelayString = "${app.tenant.pools.sweep-interval:PT1M}",
      fixedDelayString = "${app.tenant.pools.sweep-interval:PT1M}")
  void sweep() {
    this.pools.sweepIdle();
  }
}
