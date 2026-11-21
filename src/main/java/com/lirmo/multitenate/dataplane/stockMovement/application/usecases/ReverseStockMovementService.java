package com.lirmo.multitenate.dataplane.stockMovement.application.usecases;

import com.lirmo.multitenate.dataplane.product.application.usecases.support.ProductLookupHelper;
import com.lirmo.multitenate.dataplane.stockMovement.application.usecases.support.StockLevelUpdater;
import com.lirmo.multitenate.dataplane.stockMovement.domain.exception.StockDomainException;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.command.ReverseStockMovementCommand;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.usecases.ReverseStockMovementUseCase;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.out.StockMovementAppender;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.out.StockMovementRepository;
import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
import com.lirmo.multitenate.shared.transaction.TenantTransactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReverseStockMovementService implements ReverseStockMovementUseCase {

  private final StockMovementRepository stockMovementRepository;
  private final StockMovementAppender appender;
  private final StockLevelUpdater levelUpdater;
  private final ProductLookupHelper productLookupHelper;

  @Override
  @TenantTransactional
  public StockMovement reverseStockMovement(final ReverseStockMovementCommand command) {
    final Optional<StockMovement> replay = this.stockMovementRepository.findByIdempotencyKey(command.idempotencyKey());
    if (replay.isPresent()) {
      log.info("Duplicate reversal request detected via idempotency key - returning existing movement id: {}",
          replay.get().getId());
      return replay.get();
    }

    final StockMovement original = this.stockMovementRepository.findByIdAndDeletedFalse(command.stockMovementId())
        .orElseThrow(() -> new ResourceNotFoundException("Stock movement not found with id " + command.stockMovementId()));
    if (original.getReversalOfMovementId() != null) {
      throw StockDomainException.cannotReverseAReversal(original.getId());
    }
    if (this.stockMovementRepository.existsByReversalOfMovementId(original.getId())) {
      throw StockDomainException.alreadyReversed(original.getId());
    }
    this.productLookupHelper.requireProduct(original.getProductId());

    final StockMovement reversal = original.reverse(command.reason(), command.idempotencyKey(), command.createdBy());
    reversal.validate();

    final Optional<StockMovement> recorded = this.appender.appendIfAbsent(reversal);
    if (recorded.isEmpty()) {
      // Either an identical request got there first (replay it), or another request reversed this movement under a
      // different key (then there is nothing to replay and it simply is reversed already).
      return this.stockMovementRepository.findByIdempotencyKey(command.idempotencyKey())
          .orElseThrow(() -> StockDomainException.alreadyReversed(original.getId()));
    }
    this.levelUpdater.apply(recorded.get());
    log.info("Stock movement reversed - originalId: {}, reversalId: {}, product: {}",
        original.getId(), recorded.get().getId(), recorded.get().getProductId());
    return recorded.get();
  }
}
