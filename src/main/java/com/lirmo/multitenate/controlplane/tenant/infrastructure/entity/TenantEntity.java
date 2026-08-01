package com.lirmo.multitenate.controlplane.tenant.infrastructure.entity;

import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantSlug;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantStatus;
import com.lirmo.multitenate.shared.entities.BaseEntity;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.time.Instant;

@Entity
@Table(name = "tenants")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class TenantEntity extends BaseEntity {

  @Column(name = "company_name", nullable = false, length = 200)
  private String companyName;

  @Column(name = "company_code", nullable = false, length = 100)
  private String companyCode;

  @Column(name = "email", nullable = false, length = 255)
  private String email;

  @Column(name = "slug", nullable = false, length = 55)
  private TenantSlug slug;

  @Column(name = "db_name", nullable = false, length = 63)
  private DbName dbName;

  @Column(name = "status", nullable = false, length = 30)
  @Enumerated(EnumType.STRING)
  private TenantStatus status;

  @Column(name = "provisioning_error", length = 255)
  private String provisioningError;

  @Column(name = "admin_full_name", nullable = false, length = 200)
  private String adminFullName;

  @Column(name = "admin_email", nullable = false, length = 255)
  private String adminEmail;

  @Column(name = "admin_username", nullable = false, length = 100)
  private String adminUsername;

  @Column(name = "admin_password", nullable = false, length = 255)
  private String adminPassword;

  @Column(name = "provisioning_attempts", nullable = false)
  @Builder.Default
  private int provisioningAttempts = 0;

  @Column(name = "last_provisioning_attempt_at")
  private Instant lastProvisioningAttemptAt;
}
