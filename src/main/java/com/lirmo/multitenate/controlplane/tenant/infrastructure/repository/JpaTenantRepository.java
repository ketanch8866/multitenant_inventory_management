package com.lirmo.multitenate.controlplane.tenant.infrastructure.repository;

import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantSlug;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.entity.TenantEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface JpaTenantRepository extends JpaRepository<TenantEntity,String> {
  Optional<TenantEntity> findBySlug(String slug);
  boolean existsBySlugAndDeletedFalse(TenantSlug slug);
  boolean existsByCompanyCodeAndDeletedFalse(String companyCode);
  boolean existsByEmailAndDeletedFalse(String email);
  Page<TenantEntity> findAllByDeletedFalse(Pageable pageable);
}
