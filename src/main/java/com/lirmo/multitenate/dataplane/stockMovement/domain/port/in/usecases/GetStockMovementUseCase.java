package com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.usecases;

import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;

public interface GetStockMovementUseCase {
  StockMovement getStockMovement(String stockMovementId);
}
