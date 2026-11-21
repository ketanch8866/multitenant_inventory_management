package com.lirmo.multitenate.controlplane.tenant.application.usecases;

import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantLookupHelper;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.command.UpdateTenantCommand;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.UpdateTenantUseCase;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
import com.lirmo.multitenate.shared.transaction.ControlPlaneTransactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
@ControlPlaneTransactional

public class UpdateTenantService implements UpdateTenantUseCase {

  private final TenantLookupHelper lookupHelper;
  private final TenantRepository tenantRepository;

  @Override
  public Tenant updateTenant(final UpdateTenantCommand command) {
    final Tenant existing = this.lookupHelper.requireTenant(command.tenantId());
    final String email = command.email().trim().toLowerCase();

    if (!email.equals(existing.getEmail()) && this.tenantRepository.existsByEmailAndDeletedFalse(email)) {
      throw TenantDomainException.duplicateEmail(email);
    }

    final Tenant updated = existing.toBuilder()
        .companyName(command.companyName())
        .email(email)
        .updatedAt(Instant.now())
        .updatedBy(command.updatedBy())
        .build();

    updated.validate();
    return this.tenantRepository.save(updated);
  }
}