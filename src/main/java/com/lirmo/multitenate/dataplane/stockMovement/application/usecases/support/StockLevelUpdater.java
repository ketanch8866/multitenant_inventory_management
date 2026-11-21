package com.lirmo.multitenate.dataplane.stockMovement.application.usecases.support;

import com.lirmo.multitenate.dataplane.stockMovement.domain.exception.StockDomainException;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovementType;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.out.StockLevelRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class StockLevelUpdater {

  private final StockLevelRepository levels;

  /**
   * Moves the product's level by the movement. Call it right after the movement is in the ledger and in the same
   * transaction: when it throws, the whole transaction rolls back and the ledger row goes with it.
   */
  public void apply(final StockMovement movement) {
    final String productId = movement.getProductId();
    final int quantity = movement.getQuantity();
    if (movement.getTypeMvt() == StockMovementType.IN) {
      this.levels.increase(productId, quantity);
      return;
    }
    if (!this.levels.decreaseIfAvailable(productId, quantity)) {
      final int available = this.levels.availableQuantity(productId);
      log.warn("Stock movement rejected - insufficient stock. product: {}, available: {}, requested: {}",
          productId, available, quantity);
      throw StockDomainException.insufficientStock(productId, available, quantity);
    }
  }
}
