package com.lirmo.multitenate.controlplane.tenant.application.usecases;

import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantLookupHelper;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.RetryProvisioningUseCase;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.time.Clock;

/**
 * Puts a failed tenant back in the queue. The worker resumes at the step that failed; nothing runs on this thread.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RetryProvisioningService implements RetryProvisioningUseCase {

  private final TenantLookupHelper lookupHelper;
  private final TenantRepository tenantRepository;
  private final Clock clock;

  @Override
  public Tenant retryProvisioning(final String tenantId, final String updatedBy) {
    final Tenant tenant = this.lookupHelper.requireTenant(tenantId);
    try {
      return this.tenantRepository.save(tenant.retryProvisioning(updatedBy, this.clock.instant()));
    } catch (final OptimisticLockingFailureException e) {
      log.warn("Concurrent retry-provisioning attempt detected for tenantId: {}", tenantId);
      throw TenantDomainException.concurrentRetryDetected(tenantId);
    }
  }
}
