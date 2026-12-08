package com.lirmo.multitenate.controlplane.tenant.application.usecases;

import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantRegistration;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.*;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.command.CreateTenantCommand;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.CreateTenantUseCase;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
import com.lirmo.multitenate.shared.id.IdGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.Locale;

/**
 * Registers a tenant and returns at once; the database is built by the provisioning worker, step by step. The tenant
 * is PROVISIONING until the last step is done, and its status says where it is.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CreateTenantService implements CreateTenantUseCase {

  private static final int SLUG_SUFFIX_LENGTH = 6;

  private final TenantRepository tenantRepository;
  private final TenantRegistration registration;
  private final PasswordEncoder passwordEncoder;
  private final IdGenerator idGenerator;
  private final Clock clock;

  private static String normalize(final String value) {
    return value == null ? null : value.trim().toLowerCase(Locale.ROOT);
  }

  @Override
  public Tenant createTenant(final CreateTenantCommand command) {
    final String email = normalize(command.email());
    final String companyCode = normalize(command.companyCode());
    rejectDuplicates(companyCode, email);

    final String key = this.idGenerator.newId().toString().replace("-", "");
    final Tenant draft = Tenant.builder()
        .companyName(command.companyName())
        .companyCode(companyCode)
        .email(email)
        .slug(uniqueSlug(command.companyName(), key))
        .dbName(DbName.fromKey(key))
        .status(TenantStatus.PROVISIONING)
        .provisioningStep(ProvisioningStep.first())
        .adminUsername(normalize(command.adminUsername()))
        .adminEmail(normalize(command.adminEmail()))
        .adminFullName(command.adminFullName())
        .adminPasswordHash(this.passwordEncoder.encode(command.adminRawPassword()))
        .createdAt(this.clock.instant())
        .createdBy(command.createdBy())
        .deleted(false)
        .build();

    final Tenant registered = this.registration.register(draft);
    log.info("Tenant registered, provisioning starts shortly - tenantId: {}, dbName: {}",
        registered.getId(), registered.getDbName());
    return registered;
  }

  private void rejectDuplicates(final String companyCode, final String email) {
    if (this.tenantRepository.existsByCompanyCodeAndDeletedFalse(companyCode)) {
      throw TenantDomainException.duplicateCompanyCode(companyCode);
    }
    if (this.tenantRepository.existsByEmailAndDeletedFalse(email)) {
      throw TenantDomainException.duplicateEmail(email);
    }
  }

  private TenantSlug uniqueSlug(final String companyName, final String key) {
    final TenantSlug slug = TenantSlug.fromNameOrKey(companyName, key);
    return this.tenantRepository.existsBySlugAndDeletedFalse(slug) ? slug.withSuffix(key.substring(0, SLUG_SUFFIX_LENGTH)) : slug;
  }
}
