package com.lirmo.multitenate.dataplane.category.infrastructure.adapter;

import com.lirmo.multitenate.dataplane.category.domain.model.Category;
import com.lirmo.multitenate.dataplane.category.domain.port.out.CategoryRepository;
import com.lirmo.multitenate.dataplane.category.infrastructure.entity.CategoryEntity;
import com.lirmo.multitenate.dataplane.category.infrastructure.mapper.CategoryPersistenceMapper;
import com.lirmo.multitenate.dataplane.category.infrastructure.repository.JpaCategoryRepository;
import com.lirmo.multitenate.shared.models.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class CategoryRepositoryAdapter implements CategoryRepository {

  private final JpaCategoryRepository jpaRepository;
  private final CategoryPersistenceMapper mapper;

  @Override
  public Category save(final Category category) {
    final CategoryEntity saved = this.jpaRepository.save(this.mapper.toEntity(category));
    return this.mapper.toDomain(saved);
  }

  @Override
  public Optional<Category> findByIdAndDeletedFalse(final String id) {
    return this.jpaRepository.findByIdAndDeletedFalse(id).map(this.mapper::toDomain);
  }

  @Override
  public PageResult<Category> findAllByDeletedFalse(final int page, final int size) {
    final Page<CategoryEntity> result = this.jpaRepository.findAllByDeletedFalse(
        PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "name")));

    final List<Category> content = result.getContent().stream().map(this.mapper::toDomain).toList();
    return new PageResult<>(content, result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
  }

  @Override
  public boolean existsByNameIgnoreCaseAndDeletedFalse(final String name) {
    return this.jpaRepository.existsByNameIgnoreCaseAndDeletedFalse(name);
  }
}
