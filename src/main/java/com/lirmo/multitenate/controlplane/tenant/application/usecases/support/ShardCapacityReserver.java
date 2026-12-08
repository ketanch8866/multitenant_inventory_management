package com.lirmo.multitenate.controlplane.tenant.application.usecases.support;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.ShardCapacityPort;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.ShardRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ShardCapacityReserver {

  private final ShardRepository shards;
  private final ShardCapacityPort capacity;

  /**
   * Takes a slot on the least loaded shard that still has one. The slot is held by the caller's transaction, so it
   * is kept if that commits and given back if it rolls back.
   */
  public Shard reserve() {
    for (final Shard shard : this.shards.findAllActiveOrderedByLoad()) {
      if (this.capacity.tryReserve(shard.getId())) {
        return shard;
      }
    }
    throw TenantDomainException.noShardCapacityAvailable();
  }
}
