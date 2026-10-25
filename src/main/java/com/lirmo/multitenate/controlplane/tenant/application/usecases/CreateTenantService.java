package com.lirmo.multitenate.controlplane.tenant.application.usecases;


import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantProvisioningOrchestrator;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.*;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.command.CreateTenantCommand;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.CreateTenantUseCase;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.ShardSelectionStrategy;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
public class CreateTenantService implements CreateTenantUseCase {

  private final TenantRepository tenantRepository;
  private final ShardSelectionStrategy shardSelectionStrategy;
  private final PasswordEncoder passwordEncoder;
  private final TenantProvisioningOrchestrator orchestrator;

  @Override
  public Tenant createTenant(final CreateTenantCommand command) {
    final String email = normalize(command.email());
    final String companyCode = normalize(command.companyCode());

    if (this.tenantRepository.existsByCompanyCodeAndDeletedFalse(companyCode)) {
      throw TenantDomainException.duplicateCompanyCode(companyCode);
    }
    if (this.tenantRepository.existsByEmailAndDeletedFalse(email)) {
      throw TenantDomainException.duplicateEmail(email);
    }

    final TenantSlug slug = TenantSlug.generateFrom(command.companyName());
    if (this.tenantRepository.existsBySlugAndDeletedFalse(slug)) {
      throw TenantDomainException.duplicateSlug(slug.getValue());
    }
    final DbName dbName = DbName.fromSlug(slug);

    final Shard shard = this.shardSelectionStrategy.selectShardForNewTenant();
    final String adminPasswordHash = this.passwordEncoder.encode(command.adminRawPassword());

    Tenant tenant = Tenant.builder()
        .companyName(command.companyName())
        .companyCode(companyCode)
        .email(email)
        .slug(slug)
        .dbName(dbName)
        .shardId(shard.getId())
        .status(TenantStatus.PROVISIONING)
        .adminUsername(normalize(command.adminUsername()))
        .adminEmail(normalize(command.adminEmail()))
        .adminFullName(command.adminFullName())
        .adminPasswordHash(adminPasswordHash)
        .createdAt(Instant.now())
        .createdBy(command.createdBy())
        .deleted(false)
        .build();

    tenant.validate();
    tenant = this.tenantRepository.save(tenant);
    log.info("Tenant row created, provisioning starting - tenantId: {}, dbName: {}", tenant.getId(), tenant.getDbName());

    return this.orchestrator.provision(tenant);
  }

  private String normalize(final String value) {
    return value == null ? null : value.trim().toLowerCase();
  }
}