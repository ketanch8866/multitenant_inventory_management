package com.lirmo.multitenate.controlplane.user.infrastructure.mapper;

import com.lirmo.multitenate.controlplane.tenant.infrastructure.entity.TenantEntity;
import com.lirmo.multitenate.controlplane.user.domain.model.User;
import com.lirmo.multitenate.controlplane.user.infrastructure.entity.UserEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;

@Component
public class UserPersistenceMapper {

  /**
   * Domain -> Persistence Entity
   */
  public UserEntity toEntity(User user) {

    if (user == null) {
      return null;
    }

    return UserEntity.builder()
        .id(user.getId())

        // Audit
        .createdAt(user.getCreatedAt())
        .createdBy(user.getCreatedBy())
        .updatedAt(user.getUpdatedAt())
        .updatedBy(user.getUpdatedBy())
        .deleted(user.getDeleted())

        // User
        .email(user.getEmail())
        .username(user.getUsername())
        .password(user.getPassword())
        .roles(user.getRoles())

        .firstName(user.getFirstName())
        .lastName(user.getLastName())

        // Relationship
        .tenant(toTenantEntity(user.getTenantId()))
        .version(user.getVersion())

        .build();
  }

  /**
   * Persistence Entity -> Domain
   */
  public User toDomain(UserEntity entity) {

    if (entity == null) {
      return null;
    }

    return User.builder()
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

        // Aggregate Reference
        .tenantId(entity.getTenantId().orElse(null))
        .version(entity.getVersion())
        .build();
  }

  /**
   * Update existing persistence entity.

   * ID and audit fields are intentionally not updated.
   */
  public void updateEntity(User user, UserEntity entity) {
    if (user == null || entity == null) {
      return;
    }
    entity.setEmail(user.getEmail());
    entity.setUsername(user.getUsername());
    entity.setPassword(user.getPassword());
    entity.setRoles(user.getRoles());
    entity.setFirstName(user.getFirstName());
    entity.setLastName(user.getLastName());
    entity.setDeleted(user.getDeleted());
    entity.setTenant(toTenantEntity(user.getTenantId()));
  }

  @PersistenceContext
  private EntityManager entityManager;

  private TenantEntity toTenantEntity(String tenantId) {
    return entityManager.getReference(TenantEntity.class, tenantId);
  }
}