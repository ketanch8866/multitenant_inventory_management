package com.lirmo.multitenate.controlplane.tenant.application.usecases;

import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantLookupHelper;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantStatus;
import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
import com.lirmo.multitenate.testsupport.FakeTenants;
import com.lirmo.multitenate.testsupport.RecordingConnectionCache;
import com.lirmo.multitenate.testsupport.RecordingRefreshTokens;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DeactivateTenantServiceTest {

  private final FakeTenants tenants = new FakeTenants(Tenant.builder()
      .id("tenant-1")
      .status(TenantStatus.ACTIVE)
      .deleted(false)
      .companyName("Acme")
      .build());
  private final RecordingRefreshTokens refreshTokens = new RecordingRefreshTokens();
  private final RecordingConnectionCache connections = new RecordingConnectionCache();
  private final DeactivateTenantService service = new DeactivateTenantService(
      new TenantLookupHelper(this.tenants),
      this.tenants,
      this.connections,
      this.refreshTokens);

  @Test
  void deactivatingATenantEndsEverySessionOfThatTenant() {
    final Tenant result = this.service.deactivateTenant("tenant-1", "root-1");

    assertEquals(TenantStatus.INACTIVE, result.getStatus());
    assertEquals(List.of("tenant-1"), this.refreshTokens.revokedTenants);
    assertEquals(List.of("tenant-1"), this.connections.evictions);
  }

  @Test
  void deactivatingAnUnknownTenantEndsNothing() {
    assertThrows(ResourceNotFoundException.class, () -> this.service.deactivateTenant("nobody", "root-1"));

    assertTrue(this.refreshTokens.revokedTenants.isEmpty());
    assertTrue(this.connections.evictions.isEmpty());
  }
}
