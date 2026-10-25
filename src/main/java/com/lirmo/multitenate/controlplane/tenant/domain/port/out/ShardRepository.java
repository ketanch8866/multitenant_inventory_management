package com.lirmo.multitenate.controlplane.tenant.domain.port.out;

import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;

import java.util.List;
import java.util.Optional;

public interface ShardRepository {

  Optional<Shard> findById(String id);

  List<Shard> findAllActiveOrderedByLoad();

  Shard save(Shard shard);
}
