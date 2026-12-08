package com.lirmo.multitenate.controlplane.tenant.domain.port.out;

public interface ShardCapacityPort {

  /**
   * Takes one tenant slot on the shard if it is active and not full. Atomic, so concurrent sign-ups cannot overshoot.
   */
  boolean tryReserve(String shardId);
}
