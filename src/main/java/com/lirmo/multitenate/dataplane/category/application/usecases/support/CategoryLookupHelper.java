package com.lirmo.multitenate.dataplane.category.application.usecases.support;

import com.lirmo.multitenate.dataplane.category.domain.model.Category;
import com.lirmo.multitenate.dataplane.category.domain.port.out.CategoryRepository;
import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CategoryLookupHelper {

  private final CategoryRepository categoryRepository;

  public Category requireCategory(final String categoryId) {
    return this.categoryRepository.findByIdAndDeletedFalse(categoryId)
        .orElseThrow(() -> new ResourceNotFoundException("Category not found with id " + categoryId));
  }
}
