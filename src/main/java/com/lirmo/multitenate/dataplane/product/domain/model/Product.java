package com.lirmo.multitenate.dataplane.product.domain.model;

import com.lirmo.multitenate.dataplane.product.domain.exception.ProductDomainException;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;

import java.time.Instant;

@Getter
@Builder(toBuilder = true)
@EqualsAndHashCode(of = "id")
public class Product {

  private final String id;
  private final String name;
  private final String reference;
  private final String description;
  private final Integer alertThreshold;
  private final Money price;
  private final String categoryId;

  private final Long version;

  private final Instant createdAt;
  private final String createdBy;
  private final Instant updatedAt;
  private final String updatedBy;
  private final Boolean deleted;

  public Product softDelete(final String deletedBy) {
    return this.toBuilder().deleted(true).updatedAt(Instant.now()).updatedBy(deletedBy).build();
  }

  public void validate() {
    if (this.name == null || this.name.isBlank()) {
      throw ProductDomainException.blankName();
    }
    if (this.reference == null || this.reference.isBlank()) {
      throw ProductDomainException.blankReference();
    }
    if (this.alertThreshold == null || this.alertThreshold < 0) {
      throw ProductDomainException.invalidAlertThreshold();
    }
  }
}
