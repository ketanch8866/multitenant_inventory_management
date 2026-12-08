package com.lirmo.multitenate.controlplane.tenant.infrastructure.mapper;

import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.entity.TenantEntity;
import org.springframework.stereotype.Component;

@Component
public class TenantPersistenceMapper {

  public TenantEntity toEntity(final Tenant tenant) {
    if (tenant == null)
      return null;
    return TenantEntity.builder()
        .id(tenant.getId())
        .createdAt(tenant.getCreatedAt())
        .createdBy(tenant.getCreatedBy())
        .updatedAt(tenant.getUpdatedAt())
        .updatedBy(tenant.getUpdatedBy())
        .deleted(tenant.getDeleted())
        .companyName(tenant.getCompanyName())
        .companyCode(tenant.getCompanyCode())
        .email(tenant.getEmail())
        .slug(tenant.getSlug())
        .dbName(tenant.getDbName())
        .shardId(tenant.getShardId())
        .status(tenant.getStatus())
        .provisioningError(tenant.getProvisioningError())
        .adminFullName(tenant.getAdminFullName())
        .adminEmail(tenant.getAdminEmail())
        .adminUsername(tenant.getAdminUsername())
        .adminPassword(tenant.getAdminPasswordHash())
        .version(tenant.getVersion())
        .provisioningAttempts(tenant.getProvisioningAttempts())
        .lastProvisioningAttemptAt(tenant.getLastProvisioningAttemptAt())
        .provisioningStep(tenant.getProvisioningStep())
        .provisioningLeaseOwner(tenant.getProvisioningLeaseOwner())
        .provisioningLeaseUntil(tenant.getProvisioningLeaseUntil())
        .activatedAt(tenant.getActivatedAt())
        .build();
  }

  public Tenant toDomain(final TenantEntity entity) {
    if (entity == null)
      return null;
    return Tenant.builder()
        .id(entity.getId())
        .createdAt(entity.getCreatedAt())
        .createdBy(entity.getCreatedBy())
        .updatedAt(entity.getUpdatedAt())
        .updatedBy(entity.getUpdatedBy())
        .deleted(entity.getDeleted())
        .companyName(entity.getCompanyName())
        .companyCode(entity.getCompanyCode())
        .email(entity.getEmail())
        .slug(entity.getSlug())
        .dbName(entity.getDbName())
        .shardId(entity.getShardId())
        .status(entity.getStatus())
        .provisioningError(entity.getProvisioningError())
        .adminFullName(entity.getAdminFullName())
        .adminEmail(entity.getAdminEmail())
        .adminUsername(entity.getAdminUsername())
        .adminPasswordHash(entity.getAdminPassword())
        .version(entity.getVersion())
        .provisioningAttempts(entity.getProvisioningAttempts())
        .lastProvisioningAttemptAt(entity.getLastProvisioningAttemptAt())
        .provisioningStep(entity.getProvisioningStep())
        .provisioningLeaseOwner(entity.getProvisioningLeaseOwner())
        .provisioningLeaseUntil(entity.getProvisioningLeaseUntil())
        .activatedAt(entity.getActivatedAt())
        .build();
  }
}
