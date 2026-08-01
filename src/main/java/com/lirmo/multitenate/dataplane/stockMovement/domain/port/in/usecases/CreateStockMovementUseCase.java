package com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.usecases;

import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.command.CreateStockMovementCommand;

public interface CreateStockMovementUseCase {
  StockMovement createStockMovement(CreateStockMovementCommand command);
}
