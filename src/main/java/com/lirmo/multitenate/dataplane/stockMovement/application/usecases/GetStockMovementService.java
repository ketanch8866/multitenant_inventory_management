package com.lirmo.multitenate.dataplane.stockMovement.application.usecases;

import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.usecases.GetStockMovementUseCase;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.out.StockMovementRepository;
import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
import com.lirmo.multitenate.shared.transaction.TenantTransactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@TenantTransactional(readOnly = true)
public class GetStockMovementService implements GetStockMovementUseCase {

  private final StockMovementRepository stockMovementRepository;

  @Override
  public StockMovement getStockMovement(final String stockMovementId) {
    return this.stockMovementRepository.findByIdAndDeletedFalse(stockMovementId)
        .orElseThrow(() -> new ResourceNotFoundException("Stock movement not found with id " + stockMovementId));
  }
}
