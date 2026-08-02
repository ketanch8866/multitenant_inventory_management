package com.lirmo.multitenate.controlplane.tenant.infrastructure.adapter;

import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantSlug;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.entity.TenantEntity;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.mapper.TenantPersistenceMapper;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.repository.JpaTenantRepository;
import com.lirmo.multitenate.shared.models.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class TenantRepositoryAdapter implements TenantRepository {

  private final JpaTenantRepository jpaRepo;
  private final TenantPersistenceMapper mapper;

  @Override
  public Tenant save(final Tenant tenant) {
    return this.mapper.toDomain(this.jpaRepo.save(this.mapper.toEntity(tenant)));
  }

  @Override
  public Optional<Tenant> findById(final String id) {
    return this.jpaRepo.findById(id).map(this.mapper::toDomain);
  }

  @Override
  public Optional<Tenant> findBySlugAndDeletedFalse(final TenantSlug slug) {
    return this.jpaRepo.findBySlugAndDeletedFalse(slug).map(this.mapper::toDomain);
  }

  @Override
  public Optional<Tenant> findByCompanyCodeAndDeletedFalse(final String companyCode) {
    return this.jpaRepo.findByCompanyCodeAndDeletedFalse(companyCode).map(this.mapper::toDomain);
  }

  @Override
  public PageResult<Tenant> findAll(final int page, final int size) {
    final Page<TenantEntity> result = this.jpaRepo.findAllByDeletedFalse(PageRequest.of(page, size));
    return new PageResult<>(
        result.getContent().stream().map(this.mapper::toDomain).toList(),
        result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages()
    );
  }

  @Override
  public boolean existsBySlugAndDeletedFalse(final TenantSlug slug) {
    return this.jpaRepo.existsBySlugAndDeletedFalse(slug);
  }

  @Override
  public boolean existsByCompanyCodeAndDeletedFalse(final String companyCode) {
    return this.jpaRepo.existsByCompanyCodeAndDeletedFalse(companyCode);
  }

  @Override
  public boolean existsByEmailAndDeletedFalse(final String email) {
    return this.jpaRepo.existsByEmailAndDeletedFalse(email);
  }
}