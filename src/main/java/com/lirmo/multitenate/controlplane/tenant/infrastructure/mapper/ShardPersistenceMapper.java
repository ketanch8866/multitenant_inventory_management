package com.lirmo.multitenate.controlplane.tenant.infrastructure.mapper;

import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.entity.ShardEntity;
import org.springframework.stereotype.Component;

@Component
public class ShardPersistenceMapper {

  public ShardEntity toEntity(final Shard shard) {
    if (shard == null) {
      return null;
    }
    return ShardEntity.builder()
        .id(shard.getId())
        .createdAt(shard.getCreatedAt())
        .createdBy(shard.getCreatedBy())
        .updatedAt(shard.getUpdatedAt())
        .updatedBy(shard.getUpdatedBy())
        .deleted(shard.getDeleted())
        .version(shard.getVersion())
        .shardKey(shard.getShardKey())
        .host(shard.getHost())
        .port(shard.getPort())
        .status(shard.getStatus())
        .maxTenants(shard.getMaxTenants())
        .currentTenantCount(shard.getCurrentTenantCount())
        .build();
  }

  public Shard toDomain(final ShardEntity entity) {
    if (entity == null) {
      return null;
    }
    return Shard.builder()
        .id(entity.getId())
        .createdAt(entity.getCreatedAt())
        .createdBy(entity.getCreatedBy())
        .updatedAt(entity.getUpdatedAt())
        .updatedBy(entity.getUpdatedBy())
        .deleted(entity.getDeleted())
        .version(entity.getVersion())
        .shardKey(entity.getShardKey())
        .host(entity.getHost())
        .port(entity.getPort())
        .status(entity.getStatus())
        .maxTenants(entity.getMaxTenants())
        .currentTenantCount(entity.getCurrentTenantCount())
        .build();
  }
}
