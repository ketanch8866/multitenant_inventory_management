package com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.usecases;

import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.shared.models.PageResult;

public interface ListStockMovementsUseCase {
  PageResult<StockMovement> listStockMovements(String productId, int page, int size);
}
