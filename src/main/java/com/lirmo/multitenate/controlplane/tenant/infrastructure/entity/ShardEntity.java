package com.lirmo.multitenate.controlplane.tenant.infrastructure.entity;

import com.lirmo.multitenate.controlplane.tenant.domain.model.ShardStatus;
import com.lirmo.multitenate.shared.entities.BaseEntity;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

@Entity
@Table(name = "shards")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class ShardEntity extends BaseEntity {

  @Column(name = "shard_key", nullable = false, length = 50)
  private String shardKey;

  @Column(name = "host", nullable = false, length = 255)
  private String host;

  @Column(name = "port", nullable = false)
  private int port;

  @Column(name = "status", nullable = false, length = 20)
  @Enumerated(EnumType.STRING)
  private ShardStatus status;

  @Column(name = "max_tenants", nullable = false)
  private int maxTenants;

  @Column(name = "current_tenant_count", nullable = false)
  private int currentTenantCount;
}
