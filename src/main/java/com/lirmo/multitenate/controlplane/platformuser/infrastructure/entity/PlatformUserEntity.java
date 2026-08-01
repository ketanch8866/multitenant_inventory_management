package com.lirmo.multitenate.controlplane.platformuser.infrastructure.entity;

import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformRole;
import com.lirmo.multitenate.shared.entities.BaseEntity;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.util.Set;


@Entity
@Table(name = "platform_users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class PlatformUserEntity extends BaseEntity {
  @Column(name = "email", nullable = false,  length = 255)
  private String email;

  @Column(name = "username", nullable = false,  length = 255)
  private String username;

  @Column(name = "password", nullable = false, length = 255)
  private String password;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(
      name = "platform_user_roles",
      joinColumns = @JoinColumn(name = "platform_user_id")
  )
  @Column(name = "role", nullable = false, length = 50)
  @Enumerated(EnumType.STRING)
  private Set<PlatformRole> roles;

  @Column(name = "first_name", nullable = false)
  private String firstName;

  @Column(name = "last_name", nullable = false)
  private String lastName;

 }