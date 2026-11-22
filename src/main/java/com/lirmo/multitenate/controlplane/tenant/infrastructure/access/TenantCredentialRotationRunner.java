package com.lirmo.multitenate.controlplane.tenant.infrastructure.access;

import com.lirmo.multitenate.controlplane.tenant.domain.model.RotationReport;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.RotateTenantCredentialsUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class TenantCredentialRotationRunner {

  private final TenantRotationProperties properties;
  private final RotateTenantCredentialsUseCase rotation;

  @Scheduled(
      initialDelayString = "${app.tenant.access.rotation.initial-delay:PT10M}",
      fixedDelayString = "${app.tenant.access.rotation.interval:PT1H}")
  void rotateDue() {
    if (!this.properties.enabled()) {
      return;
    }
    final RotationReport report = this.rotation.rotateDue();
    if (report.rotated() > 0 || report.failed() > 0) {
      log.info("Scheduled password rotation finished - rotated: {}, failed: {}", report.rotated(), report.failed());
    }
  }
}
