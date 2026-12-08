package com.lirmo.multitenate.controlplane.tenant.application.usecases.support;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.model.ShardStatus;
import com.lirmo.multitenate.testsupport.FakeShardCapacity;
import com.lirmo.multitenate.testsupport.InMemoryShards;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ShardCapacityReserverTest {

  private final InMemoryShards shards = new InMemoryShards();
  private final FakeShardCapacity capacity = new FakeShardCapacity();
  private final ShardCapacityReserver reserver = new ShardCapacityReserver(this.shards, this.capacity);

  @Test
  void takesASlotOnTheLeastLoadedShardWhenItHasRoom() {
    addShard("s1", 3);
    addShard("s2", 3);

    assertEquals("s1", this.reserver.reserve().getId());

    assertEquals(2, this.capacity.free("s1"));
    assertEquals(List.of("s1"), this.capacity.asked());
  }

  @Test
  void movesOnToTheNextShardWhenTheFirstIsFull() {
    addShard("s1", 0);
    addShard("s2", 1);

    assertEquals("s2", this.reserver.reserve().getId());

    assertEquals(List.of("s1", "s2"), this.capacity.asked());
  }

  @Test
  void refusesWhenEveryShardIsFull() {
    addShard("s1", 0);
    addShard("s2", 0);

    assertThrows(TenantDomainException.class, this.reserver::reserve);
    assertEquals(List.of("s1", "s2"), this.capacity.asked());
  }

  @Test
  void refusesWhenThereAreNoShardsAtAll() {
    assertThrows(TenantDomainException.class, this.reserver::reserve);
  }

  private void addShard(final String id, final int freeSlots) {
    this.shards.add(Shard.builder().id(id).host("db-" + id).port(5432).status(ShardStatus.ACTIVE).build());
    this.capacity.setFree(id, freeSlots);
  }
}
