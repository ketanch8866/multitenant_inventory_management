package com.lirmo.multitenate.dataplane.stockMovement.infrastructure.adapter;

import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.out.StockMovementRepository;
import com.lirmo.multitenate.dataplane.stockMovement.infrastructure.entity.StockMovementEntity;
import com.lirmo.multitenate.dataplane.stockMovement.infrastructure.mapper.StockMovementPersistenceMapper;
import com.lirmo.multitenate.dataplane.stockMovement.infrastructure.repository.JpaStockMovementRepository;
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
public class StockMovementRepositoryAdapter implements StockMovementRepository {

  private final JpaStockMovementRepository jpaRepository;
  private final StockMovementPersistenceMapper mapper;

  @Override
  public StockMovement save(final StockMovement stockMovement) {
    return this.mapper.toDomain(this.jpaRepository.save(this.mapper.toEntity(stockMovement)));
  }

  @Override
  public Optional<StockMovement> findByIdAndDeletedFalse(final String id) {
    return this.jpaRepository.findByIdAndDeletedFalse(id).map(this.mapper::toDomain);
  }

  @Override
  public Optional<StockMovement> findByIdempotencyKey(final String idempotencyKey) {
    return this.jpaRepository.findByIdempotencyKey(idempotencyKey).map(this.mapper::toDomain);
  }

  @Override
  public boolean existsByReversalOfMovementId(final String movementId) {
    return this.jpaRepository.existsByReversalOfMovementId(movementId);
  }

  @Override
  public PageResult<StockMovement> findAllByProductIdAndDeletedFalse(final String productId, final int page, final int size) {
    final Page<StockMovementEntity> result = this.jpaRepository.findAllByProduct_IdAndDeletedFalse(
        productId, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "dateMvt")));

    final List<StockMovement> content = result.getContent().stream().map(this.mapper::toDomain).toList();
    return new PageResult<>(content, result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
  }

  @Override
  public int calculateAvailableQuantity(final String productId) {
    return this.jpaRepository.calculateAvailableQuantity(productId);
  }
}
