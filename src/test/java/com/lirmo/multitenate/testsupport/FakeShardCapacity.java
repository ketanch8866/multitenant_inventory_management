package com.lirmo.multitenate.testsupport;

import com.lirmo.multitenate.controlplane.tenant.domain.port.out.ShardCapacityPort;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Shard slots held in memory: tryReserve gives one out while there are any. */
public final class FakeShardCapacity implements ShardCapacityPort {

  private final Map<String, Integer> free = new HashMap<>();
  private final List<String> asked = new ArrayList<>();

  public void setFree(final String shardId, final int slots) {
    this.free.put(shardId, slots);
  }

  public int free(final String shardId) {
    return this.free.getOrDefault(shardId, 0);
  }

  /** Every shard that was asked for a slot, in order. */
  public List<String> asked() {
    return this.asked;
  }

  @Override
  public boolean tryReserve(final String shardId) {
    this.asked.add(shardId);
    final int slots = this.free.getOrDefault(shardId, 0);
    if (slots <= 0) {
      return false;
    }
    this.free.put(shardId, slots - 1);
    return true;
  }
}
