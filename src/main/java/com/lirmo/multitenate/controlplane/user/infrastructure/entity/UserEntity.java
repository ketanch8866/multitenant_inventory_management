package com.lirmo.multitenate.controlplane.user.infrastructure.entity;

import com.lirmo.multitenate.controlplane.tenant.infrastructure.entity.TenantEntity;
import com.lirmo.multitenate.controlplane.user.domain.model.UserRole;
import com.lirmo.multitenate.shared.entities.BaseEntity;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.util.Optional;
import java.util.Set;


@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class UserEntity extends BaseEntity  {
  @Column(name = "email", nullable = false,  length = 255)
  private String email;

  @Column(name = "username", nullable = false,  length = 255)
  private String username;

  @Column(name = "password", nullable = false, length = 255)
  private String password;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(
      name = "user_roles",
      joinColumns = @JoinColumn(name = "user_id")
  )
  @Enumerated(EnumType.STRING)
  @Column(name = "role", nullable = false, length = 50)
  private Set<UserRole> roles;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "tenant_id",foreignKey = @ForeignKey(name = "fk_user_tenant_id"))
  private TenantEntity tenant;


  @Column(name = "first_name", nullable = false)
  private String firstName;

  @Column(name = "last_name", nullable = false)
  private String lastName;

  public Optional<String> getTenantId() {

    return Optional.ofNullable(tenant)
        .map(TenantEntity::getId);

  }

}
