package com.lirmo.multitenate.dataplane.category.infrastructure.repository;

import com.lirmo.multitenate.dataplane.category.infrastructure.entity.CategoryEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface JpaCategoryRepository extends JpaRepository<CategoryEntity, String> {

  Optional<CategoryEntity> findByIdAndDeletedFalse(String id);

  Page<CategoryEntity> findAllByDeletedFalse(Pageable pageable);

  boolean existsByNameIgnoreCaseAndDeletedFalse(String name);
}
