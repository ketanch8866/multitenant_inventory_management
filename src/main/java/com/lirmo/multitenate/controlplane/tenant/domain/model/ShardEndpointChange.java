package com.lirmo.multitenate.controlplane.tenant.domain.model;

/**
 * What pointing a registered shard at a host and port did.
 */
public enum ShardEndpointChange {
  /**
   * The shard has the given host and port now; it had others before.
   */
  CHANGED,
  /**
   * The shard already had them, so nothing was written.
   */
  UNCHANGED,
  /**
   * No shard is registered under that key, so nothing was written.
   */
  UNKNOWN_SHARD
}
  