package com.lirmo.multitenate.testsupport;

import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantSlug;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
import com.lirmo.multitenate.shared.models.PageResult;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Only save and findById are expected; any other call is a bug in the code under test.
 */
public final class FakeTenants implements TenantRepository {

  private final Map<String, Tenant> byId = new LinkedHashMap<>();

  public FakeTenants(final Tenant... tenants) {
    for (final Tenant tenant : tenants) {
      this.byId.put(tenant.getId(), tenant);
    }
  }

  public Tenant get(final String id) {
    return this.byId.get(id);
  }

  @Override
  public Tenant save(final Tenant tenant) {
    this.byId.put(tenant.getId(), tenant);
    return tenant;
  }

  @Override
  public Optional<Tenant> findById(final String id) {
    return Optional.ofNullable(this.byId.get(id));
  }

  @Override
  public Optional<Tenant> findBySlugAndDeletedFalse(final TenantSlug slug) {
    throw new UnsupportedOperationException();
  }

  @Override
  public Optional<Tenant> findByCompanyCodeAndDeletedFalse(final String companyCode) {
    throw new UnsupportedOperationException();
  }

  @Override
  public PageResult<Tenant> findAll(final int page, final int size) {
    throw new UnsupportedOperationException();
  }

  @Override
  public boolean existsBySlugAndDeletedFalse(final TenantSlug slug) {
    throw new UnsupportedOperationException();
  }

  @Override
  public boolean existsByCompanyCodeAndDeletedFalse(final String companyCode) {
    throw new UnsupportedOperationException();
  }

  @Override
  public boolean existsByEmailAndDeletedFalse(final String email) {
    throw new UnsupportedOperationException();
  }
}
