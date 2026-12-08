package com.lirmo.multitenate.controlplane.tenant.application.usecases.support;

import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantAbandonmentPort;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
import com.lirmo.multitenate.shared.transaction.ControlPlaneTransactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Everything the master database does to give up on a tenant, in one transaction: all of it happens or none of it. */
@Component
@RequiredArgsConstructor
public class TenantAbandonment {

  private final TenantAbandonmentPort abandonment;
  private final TenantRepository tenants;

  @ControlPlaneTransactional
  public void finish(final Tenant abandoned) {
    this.abandonment.forget(abandoned.getId(), abandoned.getShardId());
    this.tenants.save(abandoned);
  }
}
