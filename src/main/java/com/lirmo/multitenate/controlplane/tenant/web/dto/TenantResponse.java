package com.lirmo.multitenate.controlplane.tenant.web.dto;

import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;

import java.time.Instant;

public record TenantResponse(
    String id,
    String companyName,
    String companyCode,
    String email,
    String slug,
    String status,
    String provisioningError,
    Instant createdAt,
    Instant updatedAt,
    int provisioningAttempts,
    Instant lastProvisioningAttemptAt
) {
  public static TenantResponse from(final Tenant tenant) {
    return new TenantResponse(
        tenant.getId(), tenant.getCompanyName(), tenant.getCompanyCode(), tenant.getEmail(),
        tenant.getSlug().getValue(), tenant.getStatus().name(), tenant.getProvisioningError(),
        tenant.getCreatedAt(), tenant.getUpdatedAt(),
        tenant.getProvisioningAttempts(), tenant.getLastProvisioningAttemptAt()
    );
  }
}
