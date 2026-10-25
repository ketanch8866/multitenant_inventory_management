package com.lirmo.multitenate.controlplane.tenant.infrastructure.repository;

import com.lirmo.multitenate.controlplane.tenant.domain.model.ShardStatus;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.entity.ShardEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface JpaShardRepository extends JpaRepository<ShardEntity, String> {

  List<ShardEntity> findByStatusOrderByCurrentTenantCountAsc(ShardStatus status);
}

