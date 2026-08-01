package com.lirmo.multitenate.controlplane.platformuser.infrastructure.mapper;


import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.controlplane.platformuser.infrastructure.entity.PlatformUserEntity;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.entity.TenantEntity;
import org.springframework.stereotype.Component;

@Component
public class PlatformUserPersistenceMapper {

  /**
   * Domain -> Persistence Entity
   */
  public PlatformUserEntity toEntity(PlatformUser user) {

    if (user == null) {
      return null;
    }

    return PlatformUserEntity.builder()
        .id(user.getId())

        // Audit
        .createdAt(user.getCreatedAt())
        .createdBy(user.getCreatedBy())
        .updatedAt(user.getUpdatedAt())
        .updatedBy(user.getUpdatedBy())
        .deleted(user.isDeleted())

        // User
        .email(user.getEmail())
        .username(user.getUsername())
        .password(user.getPassword())
        .roles(user.getRoles())

        .firstName(user.getFirstName())
        .lastName(user.getLastName())

        .version(user.getVersion())

        .build();
  }

  /**
   * Persistence Entity -> Domain
   */
  public PlatformUser toDomain(PlatformUserEntity entity) {

    if (entity == null) {
      return null;
    }

    return PlatformUser.builder()
        .id(entity.getId())

        // Audit
        .createdAt(entity.getCreatedAt())
        .createdBy(entity.getCreatedBy())
        .updatedAt(entity.getUpdatedAt())
        .updatedBy(entity.getUpdatedBy())
        .deleted(entity.getDeleted())
        // User
        .email(entity.getEmail())
        .username(entity.getUsername())
        .password(entity.getPassword())
        .roles(entity.getRoles())
        .firstName(entity.getFirstName())
        .lastName(entity.getLastName())
        .version(entity.getVersion())
        .build();
  }

  /**
   * Update existing persistence entity.

   * ID and audit fields are intentionally not updated.
   */
  public void updateEntity(PlatformUser user, PlatformUserEntity entity) {

    if (user == null || entity == null) {
      return;
    }

    entity.setEmail(user.getEmail());
    entity.setUsername(user.getUsername());
    entity.setPassword(user.getPassword());

    entity.setRoles(user.getRoles());

    entity.setFirstName(user.getFirstName());
    entity.setLastName(user.getLastName());

    entity.setDeleted(user.isDeleted());

  }

  /**
   * Creates a lightweight TenantEntity reference.

   * No database query is executed.
   */
  private TenantEntity toTenantEntity(String tenantId) {

    if (tenantId == null) {
      return null;
    }

    return TenantEntity.builder()
        .id(tenantId)
        .build();
  }
}