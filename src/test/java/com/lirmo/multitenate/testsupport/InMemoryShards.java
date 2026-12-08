package com.lirmo.multitenate.testsupport;

import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.ShardRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Shards in the order they were added, which is the order of "least loaded first" for a test. */
public final class InMemoryShards implements ShardRepository {

  private final List<Shard> shards = new ArrayList<>();

  public void add(final Shard shard) {
    this.shards.add(shard);
  }

  @Override
  public Optional<Shard> findById(final String id) {
    return this.shards.stream().filter(shard -> shard.getId().equals(id)).findFirst();
  }

  @Override
  public List<Shard> findAllActiveOrderedByLoad() {
    return List.copyOf(this.shards);
  }

  @Override
  public Shard save(final Shard shard) {
    throw new UnsupportedOperationException();
  }
}
