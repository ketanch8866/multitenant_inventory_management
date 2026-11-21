package com.lirmo.multitenate.dataplane.stockMovement.application.usecases;

import com.lirmo.multitenate.dataplane.product.application.usecases.support.ProductLookupHelper;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.usecases.ListStockMovementsUseCase;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.out.StockMovementRepository;
import com.lirmo.multitenate.shared.models.PageResult;
import com.lirmo.multitenate.shared.transaction.TenantTransactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@TenantTransactional(readOnly = true)
public class ListStockMovementsService implements ListStockMovementsUseCase {

  private final StockMovementRepository stockMovementRepository;
  private final ProductLookupHelper productLookupHelper;

  @Override
  public PageResult<StockMovement> listStockMovements(final String productId, final int page, final int size) {
    this.productLookupHelper.requireProduct(productId);   // throws ResourceNotFoundException if missing
    return this.stockMovementRepository.findAllByProductIdAndDeletedFalse(productId, page, size);
  }
}
