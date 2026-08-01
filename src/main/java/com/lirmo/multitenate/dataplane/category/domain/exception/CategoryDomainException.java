package com.lirmo.multitenate.dataplane.category.domain.exception;

import com.lirmo.multitenate.shared.exception.DomainException;


public final class CategoryDomainException extends DomainException {

  private CategoryDomainException(final String message) {
    super(message);
  }

  public static CategoryDomainException blankName() {
    return new CategoryDomainException("Category name must not be blank");
  }

  public static CategoryDomainException duplicateName(final String name) {
    return new CategoryDomainException("Category with name '%s' already exists".formatted(name));
  }

  public static CategoryDomainException staleVersion(final String categoryId) {
    return new CategoryDomainException(
        "Category '%s' was modified by someone else since you last loaded it. Please refresh and try again."
            .formatted(categoryId));
  }
}
