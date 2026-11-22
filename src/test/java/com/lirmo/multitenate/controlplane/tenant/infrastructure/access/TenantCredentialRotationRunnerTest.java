package com.lirmo.multitenate.controlplane.tenant.infrastructure.access;

import com.lirmo.multitenate.controlplane.tenant.domain.model.RotationPolicy;
import com.lirmo.multitenate.controlplane.tenant.domain.model.RotationReport;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.RotateTenantCredentialsUseCase;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TenantCredentialRotationRunnerTest {

  private final CountingRotation rotation = new CountingRotation();

  @Test
  void doesNothingWhileRotationIsSwitchedOff() {
    new TenantCredentialRotationRunner(new TenantRotationProperties(false, Duration.ofDays(90), 20), this.rotation).rotateDue();

    assertEquals(0, this.rotation.runs);
  }

  @Test
  void runsTheRotationWhenItIsSwitchedOn() {
    new TenantCredentialRotationRunner(new TenantRotationProperties(true, Duration.ofDays(90), 20), this.rotation).rotateDue();

    assertEquals(1, this.rotation.runs);
  }

  @Test
  void theSettingsBecomeTheRotationPolicy() {
    final RotationPolicy policy = new TenantRotationProperties(true, Duration.ofDays(30), 7).policy();

    assertEquals(new RotationPolicy(Duration.ofDays(30), 7), policy);
  }

  private static final class CountingRotation implements RotateTenantCredentialsUseCase {
    private int runs;

    @Override
    public void rotate(final String tenantId, final String requestedBy) {
      throw new UnsupportedOperationException();
    }

    @Override
    public RotationReport rotateDue() {
      this.runs++;
      return new RotationReport(1, 0);
    }
  }
}
