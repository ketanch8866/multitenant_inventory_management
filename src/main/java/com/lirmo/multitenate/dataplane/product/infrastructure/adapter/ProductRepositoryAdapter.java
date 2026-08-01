package com.lirmo.multitenate.dataplane.product.infrastructure.adapter;

import com.lirmo.multitenate.dataplane.product.domain.model.Product;
import com.lirmo.multitenate.dataplane.product.domain.port.out.ProductRepository;
import com.lirmo.multitenate.dataplane.product.infrastructure.entity.ProductEntity;
import com.lirmo.multitenate.dataplane.product.infrastructure.mapper.ProductPersistenceMapper;
import com.lirmo.multitenate.dataplane.product.infrastructure.repository.JpaProductRepository;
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
public class ProductRepositoryAdapter implements ProductRepository {

  private final JpaProductRepository jpaRepository;
  private final ProductPersistenceMapper mapper;

  @Override
  public Product save(final Product product) {
    final ProductEntity saved = this.jpaRepository.save(this.mapper.toEntity(product));
    return this.mapper.toDomain(saved);
  }

  @Override
  public Optional<Product> findByIdAndDeletedFalse(final String id) {
    return this.jpaRepository.findByIdAndDeletedFalse(id).map(this.mapper::toDomain);
  }

  @Override
  public Optional<Product> findByIdForUpdate(final String id) {
    return this.jpaRepository.findByIdForUpdate(id).map(this.mapper::toDomain);
  }

  @Override
  public PageResult<Product> findAllByDeletedFalse(final int page, final int size) {
    final Page<ProductEntity> result = this.jpaRepository.findAllByDeletedFalse(
        PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "name")));

    final List<Product> content = result.getContent().stream().map(this.mapper::toDomain).toList();
    return new PageResult<>(content, result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
  }

  @Override
  public boolean existsByReferenceIgnoreCaseAndDeletedFalse(final String reference) {
    return this.jpaRepository.existsByReferenceIgnoreCaseAndDeletedFalse(reference);
  }
}
