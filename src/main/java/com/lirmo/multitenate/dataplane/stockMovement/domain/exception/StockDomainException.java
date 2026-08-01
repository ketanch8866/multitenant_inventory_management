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
}
