package com.lirmo.multitenate.controlplane.tenant.domain.port.out;

public interface TenantAbandonmentPort {

  /**
   * Forgets everything the master database holds about a tenant that was given up on: its stored database credentials
   * and schema state, its users, and the slot it took on its shard. Meant to run inside the caller's transaction.
   */
  void forget(String tenantId, String shardId);
}
