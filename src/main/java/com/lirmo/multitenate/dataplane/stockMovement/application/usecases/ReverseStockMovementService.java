package com.lirmo.multitenate.dataplane.stockMovement.application.usecases;

import com.lirmo.multitenate.dataplane.product.domain.model.Product;
import com.lirmo.multitenate.dataplane.product.domain.port.out.ProductRepository;
import com.lirmo.multitenate.dataplane.stockMovement.domain.exception.StockDomainException;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovementType;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.command.ReverseStockMovementCommand;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.usecases.ReverseStockMovementUseCase;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.out.StockMovementRepository;
import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
import com.lirmo.multitenate.shared.transaction.TenantTransactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReverseStockMovementService implements ReverseStockMovementUseCase {

  private final StockMovementRepository stockMovementRepository;
  private final ProductRepository productRepository;

  @Override
  @TenantTransactional
  public StockMovement reverseStockMovement(final ReverseStockMovementCommand command) {

    final var existing = this.stockMovementRepository.findByIdempotencyKey(command.idempotencyKey());
    if (existing.isPresent()) {
      log.info("Duplicate reversal request detected via idempotency key - returning existing movement id: {}",
          existing.get().getId());
      return existing.get();
    }

    final StockMovement original = this.stockMovementRepository.findByIdAndDeletedFalse(command.stockMovementId())
        .orElseThrow(() -> new ResourceNotFoundException("Stock movement not found with id " + command.stockMovementId()));

    if (original.getReversalOfMovementId() != null) {
      throw StockDomainException.cannotReverseAReversal(original.getId());
    }
    if (this.stockMovementRepository.existsByReversalOfMovementId(original.getId())) {
      throw StockDomainException.alreadyReversed(original.getId());
    }

    final Product product = this.productRepository.findByIdForUpdate(original.getProductId())
        .orElseThrow(() -> new ResourceNotFoundException("Product not found with id " + original.getProductId()));

    final StockMovement reversal = original.reverse(command.reason(), command.idempotencyKey(), command.createdBy());

    if (reversal.getTypeMvt() == StockMovementType.OUT) {
      final int available = this.stockMovementRepository.calculateAvailableQuantity(product.getId());
      if (available < reversal.getQuantity()) {
        log.warn("Reversal rejected - insufficient stock remaining. product: {}, available: {}, requested: {}",
            product.getId(), available, reversal.getQuantity());
        throw StockDomainException.insufficientStock(product.getId(), available, reversal.getQuantity());
      }
    }

    reversal.validate();
    final StockMovement saved = this.stockMovementRepository.save(reversal);
    log.info("Stock movement reversed - originalId: {}, reversalId: {}, product: {}",
        original.getId(), saved.getId(), saved.getProductId());
    return saved;
  }
}