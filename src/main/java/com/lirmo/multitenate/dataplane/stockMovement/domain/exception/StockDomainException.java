package com.lirmo.multitenate.dataplane.stockMovement.domain.exception;

import com.lirmo.multitenate.shared.exception.DomainException;

public final class StockDomainException extends DomainException {

  private StockDomainException(final String message) {
    super(message);
  }

  public static StockDomainException missingType() {
    return new StockDomainException("Stock movement type must be IN or OUT");
  }

  public static StockDomainException invalidQuantity() {
    return new StockDomainException("Stock movement quantity must be greater than zero");
  }

  public static StockDomainException missingProduct() {
    return new StockDomainException("Stock movement must reference a product");
  }

  public static StockDomainException insufficientStock(final String productId, final int available, final int requested) {
    return new StockDomainException(
        "Insufficient stock for product %s: available=%d, requested=%d".formatted(productId, available, requested));
  }

  public static StockDomainException missingIdempotencyKey() {
    return new StockDomainException("Idempotency-Key is required for stock movement requests");
  }

  public static StockDomainException alreadyReversed(final String movementId) {
    return new StockDomainException("Stock movement %s has already been reversed".formatted(movementId));
  }

  public static StockDomainException cannotReverseAReversal(final String movementId) {
    return new StockDomainException(
        "Stock movement %s is itself a reversal and cannot be reversed again".formatted(movementId));
  }
}