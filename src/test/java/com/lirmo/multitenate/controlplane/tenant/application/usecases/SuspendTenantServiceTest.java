package com.lirmo.multitenate.controlplane.tenant.application.usecases;

import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantLookupHelper;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantStatus;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantDataSourceRegistry;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantDatasourceProperties;
import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
import com.lirmo.multitenate.testsupport.FakeTenants;
import com.lirmo.multitenate.testsupport.RecordingRefreshTokens;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SuspendTenantServiceTest {

  private final FakeTenants tenants = new FakeTenants(Tenant.builder()
      .id("tenant-1")
      .status(TenantStatus.ACTIVE)
      .deleted(false)
      .companyName("Acme")
      .build());
  private final RecordingRefreshTokens refreshTokens = new RecordingRefreshTokens();
  private final SuspendTenantService service = new SuspendTenantService(
      new TenantLookupHelper(this.tenants),
      this.tenants,
      new TenantDataSourceRegistry(new TenantDatasourceProperties("admin", "secret", "org.postgresql.Driver", 5)),
      this.refreshTokens);

  @Test
  void suspendingATenantEndsEverySessionOfThatTenant() {
    final Tenant result = this.service.suspendTenant("tenant-1", "root-1");

    assertEquals(TenantStatus.SUSPENDED, result.getStatus());
    assertEquals(List.of("tenant-1"), this.refreshTokens.revokedTenants);
  }

  @Test
  void suspendingAnUnknownTenantEndsNothing() {
    assertThrows(ResourceNotFoundException.class, () -> this.service.suspendTenant("nobody", "root-1"));

    assertTrue(this.refreshTokens.revokedTenants.isEmpty());
  }
}
