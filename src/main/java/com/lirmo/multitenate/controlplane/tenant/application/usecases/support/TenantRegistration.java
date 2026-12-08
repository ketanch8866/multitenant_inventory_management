package com.lirmo.multitenate.controlplane.tenant.application.usecases.support;

import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
import com.lirmo.multitenate.shared.transaction.ControlPlaneTransactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Records a new tenant. Only master-database work happens here, so one transaction can cover all of it.
 */
@Component
@RequiredArgsConstructor
public class TenantRegistration {

  private final ShardCapacityReserver reserver;
  private final TenantRepository tenants;

  @ControlPlaneTransactional
  public Tenant register(final Tenant draft) {
    final Shard shard = this.reserver.reserve();
    final Tenant tenant = draft.toBuilder().shardId(shard.getId()).build();
    tenant.validate();
    return this.tenants.save(tenant);
  }
}
