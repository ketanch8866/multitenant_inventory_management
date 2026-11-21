package com.lirmo.multitenate.dataplane.stockMovement.application.usecases;

import com.lirmo.multitenate.dataplane.product.application.usecases.support.ProductLookupHelper;
import com.lirmo.multitenate.dataplane.product.domain.model.Product;
import com.lirmo.multitenate.dataplane.stockMovement.application.usecases.support.StockLevelUpdater;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.command.CreateStockMovementCommand;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.usecases.CreateStockMovementUseCase;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.out.StockMovementAppender;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.out.StockMovementRepository;
import com.lirmo.multitenate.shared.transaction.TenantTransactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class CreateStockMovementService implements CreateStockMovementUseCase {

  private final StockMovementRepository stockMovementRepository;
  private final StockMovementAppender appender;
  private final StockLevelUpdater levelUpdater;
  private final ProductLookupHelper productLookupHelper;

  @Override
  @TenantTransactional
  public StockMovement createStockMovement(final CreateStockMovementCommand command) {
    final Optional<StockMovement> replay = this.stockMovementRepository.findByIdempotencyKey(command.idempotencyKey());
    if (replay.isPresent()) {
      log.info("Duplicate request detected via idempotency key - returning existing movement id: {}",
          replay.get().getId());
      return replay.get();
    }

    final Product product = this.productLookupHelper.requireProduct(command.productId());
    final StockMovement movement = StockMovement.builder()
        .typeMvt(command.typeMvt())
        .quantity(command.quantity())
        .dateMvt(command.dateMvt())
        .comment(command.comment())
        .productId(product.getId())
        .idempotencyKey(command.idempotencyKey())
        .createdBy(command.createdBy())
        .deleted(false)
        .build();
    movement.validate();

    final Optional<StockMovement> recorded = this.appender.appendIfAbsent(movement);
    if (recorded.isEmpty()) {
      return this.stockMovementRepository.findByIdempotencyKey(command.idempotencyKey()).orElseThrow(
          () -> new IllegalStateException("A stock movement conflicted with one that cannot be found afterwards"));
    }
    this.levelUpdater.apply(recorded.get());
    log.info("Stock movement created - id: {}, product: {}, type: {}, qty: {}",
        recorded.get().getId(), recorded.get().getProductId(), recorded.get().getTypeMvt(), recorded.get().getQuantity());
    return recorded.get();
  }
}
