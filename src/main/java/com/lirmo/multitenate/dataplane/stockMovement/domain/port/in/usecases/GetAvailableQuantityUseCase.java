package com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.usecases;


public interface GetAvailableQuantityUseCase {
  int getAvailableQuantity(String productId);
}
