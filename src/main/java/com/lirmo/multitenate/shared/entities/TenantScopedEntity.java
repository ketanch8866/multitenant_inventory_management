package com.lirmo.multitenate.shared.entities;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.TenantId;

@Getter
@MappedSuperclass
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public class TenantScopedEntity extends BaseEntity{
  @TenantId
  @Column(name = "tenant_id", nullable = false, updatable = false, length = 36)
  private String tenantId;
}
