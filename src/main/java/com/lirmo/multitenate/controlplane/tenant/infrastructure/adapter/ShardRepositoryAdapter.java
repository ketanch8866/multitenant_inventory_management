package com.lirmo.multitenate.controlplane.tenant.infrastructure.adapter;

import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.model.ShardStatus;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.ShardRepository;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.mapper.ShardPersistenceMapper;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.repository.JpaShardRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class ShardRepositoryAdapter implements ShardRepository {

  private final JpaShardRepository jpaRepo;
  private final ShardPersistenceMapper mapper;

  @Override
  public Optional<Shard> findById(final String id) {
    return this.jpaRepo.findById(id).map(this.mapper::toDomain);
  }

  @Override
  public List<Shard> findAllActiveOrderedByLoad() {
    return this.jpaRepo.findByStatusOrderByCurrentTenantCountAsc(ShardStatus.ACTIVE).stream()
        .map(this.mapper::toDomain)
        .toList();
  }

  @Override
  public Shard save(final Shard shard) {
    return this.mapper.toDomain(this.jpaRepo.save(this.mapper.toEntity(shard)));
  }
}

