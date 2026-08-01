package com.lirmo.multitenate.dataplane.category.domain.model;

import com.lirmo.multitenate.dataplane.category.domain.exception.CategoryDomainException;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;

import java.time.Instant;

@Getter
@Builder(toBuilder = true)
@EqualsAndHashCode(of = "id")
public class Category {

  private final String id;
  private final String name;
  private final String description;

 private final Long version;

  private final Instant createdAt;
  private final String createdBy;
  private final Instant updatedAt;
  private final String updatedBy;
  private final Boolean deleted;

  public Category softDelete(final String deletedBy) {
    return this.toBuilder()
        .deleted(true)
        .updatedAt(Instant.now())
        .updatedBy(deletedBy)
        .build();
  }

  public void validate() {
    if (this.name == null || this.name.isBlank()) {
      throw CategoryDomainException.blankName();
    }
  }
}
