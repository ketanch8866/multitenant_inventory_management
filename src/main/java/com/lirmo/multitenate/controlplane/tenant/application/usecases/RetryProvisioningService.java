package com.lirmo.multitenate.controlplane.tenant.application.usecases;


import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantLookupHelper;
import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantProvisioningOrchestrator;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.RetryProvisioningUseCase;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class RetryProvisioningService implements RetryProvisioningUseCase {

  private final TenantLookupHelper lookupHelper;
  private final TenantRepository tenantRepository;
  private final TenantProvisioningOrchestrator orchestrator;

  @Override
  public Tenant retryProvisioning(final String tenantId, final String updatedBy) {
    final Tenant tenant = this.lookupHelper.requireTenant(tenantId);
    final Tenant retrying;
    try {
      retrying = this.tenantRepository.save(tenant.retryProvisioning(updatedBy));
    } catch (final OptimisticLockingFailureException e) {
      log.warn("Concurrent retry-provisioning attempt detected for tenantId: {}", tenantId);
      throw TenantDomainException.concurrentRetryDetected(tenantId);
    }
    return this.orchestrator.provision(retrying);
  }
}