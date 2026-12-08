package com.lirmo.multitenate.controlplane.tenant.infrastructure.provisioning;

import com.lirmo.multitenate.controlplane.tenant.domain.model.ProvisioningPolicy;
import com.lirmo.multitenate.controlplane.tenant.domain.model.ProvisioningWorkerId;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.ProvisionTenantsUseCase;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TenantProvisioningRunnerTest {

  private static final ProvisioningWorkerId WORKER = new ProvisioningWorkerId("host-1");

  @Test
  void doesNothingWhileProvisioningIsSwitchedOff() {
    final WaitingTenants waiting = new WaitingTenants(5);

    runner(false, 10, waiting).provisionWaitingTenants();

    assertEquals(0, waiting.calls());
  }

  @Test
  void takesTenantsUntilNoneIsWaiting() {
    final WaitingTenants waiting = new WaitingTenants(3);

    runner(true, 10, waiting).provisionWaitingTenants();

    assertEquals(4, waiting.calls());
    assertEquals(0, waiting.remaining());
  }

  @Test
  void takesNoMoreThanTheConfiguredNumberInOneRun() {
    final WaitingTenants waiting = new WaitingTenants(100);

    runner(true, 3, waiting).provisionWaitingTenants();

    assertEquals(3, waiting.calls());
    assertEquals(97, waiting.remaining());
  }

  @Test
  void claimsAsTheWorkerOfThisInstance() {
    final WaitingTenants waiting = new WaitingTenants(1);

    runner(true, 10, waiting).provisionWaitingTenants();

    assertEquals(List.of("host-1", "host-1"), waiting.owners());
  }

  @Test
  void theSettingsBecomeTheProvisioningPolicy() {
    assertEquals(new ProvisioningPolicy(Duration.ofMinutes(2)),
        new TenantProvisioningProperties(true, Duration.ofMinutes(2), 5).policy());
  }

  private static TenantProvisioningRunner runner(final boolean enabled, final int perRun, final WaitingTenants waiting) {
    return new TenantProvisioningRunner(new TenantProvisioningProperties(enabled, Duration.ofMinutes(5), perRun), waiting, WORKER);
  }

  private static final class WaitingTenants implements ProvisionTenantsUseCase {
    private int remaining;
    private final List<String> owners = new ArrayList<>();

    WaitingTenants(final int remaining) {
      this.remaining = remaining;
    }

    int calls() {
      return this.owners.size();
    }

    int remaining() {
      return this.remaining;
    }

    List<String> owners() {
      return this.owners;
    }

    @Override
    public boolean provisionNext(final String owner) {
      this.owners.add(owner);
      if (this.remaining == 0) {
        return false;
      }
      this.remaining--;
      return true;
    }
  }
}
