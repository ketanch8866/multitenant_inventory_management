package com.lirmo.multitenate.dataplane.product.domain.exception;

import com.lirmo.multitenate.shared.exception.DomainException;

public final class ProductDomainException extends DomainException {

  private ProductDomainException(final String message) {
    super(message);
  }

  public static ProductDomainException blankName() {
    return new ProductDomainException("Product name must not be blank");
  }

  public static ProductDomainException blankReference() {
    return new ProductDomainException("Product reference must not be blank");
  }

  public static ProductDomainException invalidAlertThreshold() {
    return new ProductDomainException("Product alert threshold must be zero or greater");
  }

  public static ProductDomainException duplicateReference(final String reference) {
    return new ProductDomainException("Product with reference '%s' already exists".formatted(reference));
  }

  public static ProductDomainException staleVersion(final String productId) {
    return new ProductDomainException(
        "Product '%s' was modified by someone else since you last loaded it. Please refresh and try again."
            .formatted(productId));
  }
}
