package com.lirmo.multitenate.testsupport;

import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantConnectionCache;

import java.util.ArrayList;
import java.util.List;

/**
 * Remembers which tenants had their connections dropped.
 */
public final class RecordingConnectionCache implements TenantConnectionCache {

  public final List<String> evictions = new ArrayList<>();

  @Override
  public void evict(final String tenantId) {
    this.evictions.add(tenantId);
  }
}
