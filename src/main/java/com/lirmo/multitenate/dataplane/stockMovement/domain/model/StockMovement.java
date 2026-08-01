package com.lirmo.multitenate.dataplane.stockMovement.domain.model;

import com.lirmo.multitenate.dataplane.stockMovement.domain.exception.StockDomainException;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;

import java.time.Instant;
import java.time.LocalDate;


@Getter
@Builder(toBuilder = true)
@EqualsAndHashCode(of = "id")
public class StockMovement {

  private final String id;
  private final StockMovementType typeMvt;
  private final int quantity;
  private final LocalDate dateMvt;
  private final String comment;
  private final String productId;

  private final Long version;

  private final Instant createdAt;
  private final String createdBy;
  private final Instant updatedAt;
  private final String updatedBy;
  private final Boolean deleted;

  public StockMovement softDelete(final String deletedBy) {
    return this.toBuilder().deleted(true).updatedAt(Instant.now()).updatedBy(deletedBy).build();
  }

  public void validate() {
    if (this.typeMvt == null) {
      throw StockDomainException.missingType();
    }
    if (this.quantity <= 0) {
      throw StockDomainException.invalidQuantity();
    }
    if (this.productId == null || this.productId.isBlank()) {
      throw StockDomainException.missingProduct();
    }
  }
}
