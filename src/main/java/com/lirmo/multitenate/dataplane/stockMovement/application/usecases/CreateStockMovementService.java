package com.lirmo.multitenate.dataplane.stockMovement.application.usecases;

import com.lirmo.multitenate.dataplane.product.domain.model.Product;
import com.lirmo.multitenate.dataplane.product.domain.port.out.ProductRepository;
import com.lirmo.multitenate.dataplane.stockMovement.domain.exception.StockDomainException;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovementType;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.command.CreateStockMovementCommand;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.usecases.CreateStockMovementUseCase;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.out.StockMovementRepository;
import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
import com.lirmo.multitenate.shared.transaction.TenantTransactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;


@Service
@RequiredArgsConstructor
@Slf4j
public class CreateStockMovementService implements CreateStockMovementUseCase {

  private final StockMovementRepository stockMovementRepository;
  private final ProductRepository productRepository;

  @Override
  @TenantTransactional
  public StockMovement createStockMovement(final CreateStockMovementCommand command) {

    final var existing = this.stockMovementRepository.findByIdempotencyKey(command.idempotencyKey());
    if (existing.isPresent()) {
      log.info("Duplicate request detected via idempotency key - returning existing movement id: {}",
          existing.get().getId());
      return existing.get();
    }

    final Product product = this.productRepository.findByIdForUpdate(command.productId())
        .orElseThrow(() -> new ResourceNotFoundException("Product not found with id " + command.productId()));

    if (command.typeMvt() == StockMovementType.OUT) {
      final int available = this.stockMovementRepository.calculateAvailableQuantity(product.getId());
      if (available < command.quantity()) {
        log.warn("Stock movement rejected - insufficient stock. product: {}, available: {}, requested: {}",
            product.getId(), available, command.quantity());
        throw StockDomainException.insufficientStock(product.getId(), available, command.quantity());
      }
    }

    final StockMovement movement = StockMovement.builder()
        .typeMvt(command.typeMvt())
        .quantity(command.quantity())
        .dateMvt(command.dateMvt())
        .comment(command.comment())
        .productId(product.getId())
        .idempotencyKey(command.idempotencyKey())
        .createdAt(Instant.now())
        .createdBy(command.createdBy())
        .deleted(false)
        .build();

    movement.validate();
    final StockMovement saved = this.stockMovementRepository.save(movement);
    log.info("Stock movement created - id: {}, product: {}, type: {}, qty: {}",
        saved.getId(), saved.getProductId(), saved.getTypeMvt(), saved.getQuantity());
    return saved;
  }
}