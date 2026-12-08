package com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases;

public interface AbandonProvisioningUseCase {

  /**
   * Gives up on a tenant whose provisioning failed for good: removes its database and role, gives its shard slot
   * back and deletes the tenant. Only a failed tenant that was never active qualifies.
   */
  void abandonProvisioning(String tenantId, String requestedBy);
}
