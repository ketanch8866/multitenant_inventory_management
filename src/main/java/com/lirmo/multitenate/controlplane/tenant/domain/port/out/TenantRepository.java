package com.lirmo.multitenate.controlplane.tenant.domain.port.out;

import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantSlug;
import com.lirmo.multitenate.shared.models.PageResult;

import java.util.Optional;

public interface TenantRepository {
  Tenant save(Tenant tenant);

  Optional<Tenant> findById(String id);

  Optional<Tenant> findBySlugAndDeletedFalse(TenantSlug slug);

  Optional<Tenant> findByCompanyCodeAndDeletedFalse(final String companyCode);

  PageResult<Tenant> findAll(int page, int size);

  boolean existsBySlugAndDeletedFalse(TenantSlug slug);

  boolean existsByCompanyCodeAndDeletedFalse(String companyCode);

  boolean existsByEmailAndDeletedFalse(String email);
}