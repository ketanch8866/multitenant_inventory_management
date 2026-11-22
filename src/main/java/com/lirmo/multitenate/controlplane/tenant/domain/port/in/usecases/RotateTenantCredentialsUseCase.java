package com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases;

import com.lirmo.multitenate.controlplane.tenant.domain.model.RotationReport;

public interface RotateTenantCredentialsUseCase {

  /**
   * Gives one active tenant's database role a new password, and drops this instance's connections made with the old one.
   */
  void rotate(String tenantId, String requestedBy);

  /**
   * Rotates the passwords older than the configured age, a limited number per call.
   */
  RotationReport rotateDue();
}
