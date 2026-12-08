package com.lirmo.multitenate.controlplane.tenant.domain.port.out;

import com.lirmo.multitenate.controlplane.tenant.domain.model.ShardEndpointChange;

public interface ShardEndpointPort {

  /**
   * Points the registered shard {@code shardKey} at {@code host}:{@code port}. Its status and the number of tenants
   * it holds are left alone, and a shard that was removed counts as not registered.
   */
  ShardEndpointChange repoint(String shardKey, String host, int port);
}
