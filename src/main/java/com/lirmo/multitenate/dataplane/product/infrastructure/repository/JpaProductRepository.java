package com.lirmo.multitenate.dataplane.product.infrastructure.repository;

import com.lirmo.multitenate.dataplane.product.infrastructure.entity.ProductEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface JpaProductRepository extends JpaRepository<ProductEntity, String> {

  Optional<ProductEntity> findByIdAndDeletedFalse(String id);

  Page<ProductEntity> findAllByDeletedFalse(Pageable pageable);

  boolean existsByReferenceIgnoreCaseAndDeletedFalse(String reference);

//  @Lock(LockModeType.PESSIMISTIC_WRITE)
//  @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
//  @Query("SELECT p FROM ProductEntity p WHERE p.id = :id AND p.deleted = false")
//  Optional<ProductEntity> findByIdForUpdate(@Param("id") String id);
}
