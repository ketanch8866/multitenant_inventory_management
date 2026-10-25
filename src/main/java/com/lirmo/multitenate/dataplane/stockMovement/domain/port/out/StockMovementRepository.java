package com.lirmo.multitenate.dataplane.stockMovement.domain.port.out;

import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.shared.models.PageResult;

import java.util.Optional;

public interface StockMovementRepository {

  StockMovement save(StockMovement stockMovement);

  Optional<StockMovement> findByIdAndDeletedFalse(String id);

  Optional<StockMovement> findByIdempotencyKey(String idempotencyKey);

  boolean existsByReversalOfMovementId(String movementId);

  PageResult<StockMovement> findAllByProductIdAndDeletedFalse(String productId, int page, int size);

  int calculateAvailableQuantity(String productId);
}
