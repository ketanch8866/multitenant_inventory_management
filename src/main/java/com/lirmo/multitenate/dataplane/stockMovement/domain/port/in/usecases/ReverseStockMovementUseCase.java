package com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.usecases;


import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.command.ReverseStockMovementCommand;

public interface ReverseStockMovementUseCase {
  StockMovement reverseStockMovement(ReverseStockMovementCommand command);
}
