package com.lirmo.multitenate.controlplane.tenant.infrastructure.provisioning;

import com.lirmo.multitenate.controlplane.tenant.domain.model.ProvisioningWorkerId;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.ProvisionTenantsUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Picks up waiting tenants every few seconds. It also finds those a dead instance left half done, once their lease ran out. */
@Component
@RequiredArgsConstructor
public class TenantProvisioningRunner {

  private final TenantProvisioningProperties properties;
  private final ProvisionTenantsUseCase provisioning;
  private final ProvisioningWorkerId workerId;

  @Scheduled(
      initialDelayString = "${app.tenant.provisioning.initial-delay:PT10S}",
      fixedDelayString = "${app.tenant.provisioning.poll-interval:PT5S}")
  void provisionWaitingTenants() {
    if (!this.properties.enabled()) {
      return;
    }
    int handled = 0;
    while (handled < this.properties.maxPerRun() && this.provisioning.provisionNext(this.workerId.value())) {
      handled++;
    }
  }
}
