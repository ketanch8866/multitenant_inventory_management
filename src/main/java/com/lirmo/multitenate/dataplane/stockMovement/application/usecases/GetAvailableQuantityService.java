package com.lirmo.multitenate.dataplane.stockMovement.application.usecases;

import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.usecases.GetAvailableQuantityUseCase;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.out.StockMovementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GetAvailableQuantityService implements GetAvailableQuantityUseCase {

  private final StockMovementRepository stockMovementRepository;

  @Override
  public int getAvailableQuantity(final String productId) {
    return this.stockMovementRepository.calculateAvailableQuantity(productId);
  }
}
