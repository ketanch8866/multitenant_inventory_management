package com.lirmo.multitenate.dataplane.category.application.usecases;

import com.lirmo.multitenate.dataplane.category.domain.model.Category;
import com.lirmo.multitenate.dataplane.category.domain.port.in.usecases.ListCategoriesUseCase;
import com.lirmo.multitenate.dataplane.category.domain.port.out.CategoryRepository;
import com.lirmo.multitenate.shared.models.PageResult;
import com.lirmo.multitenate.shared.transaction.TenantTransactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@TenantTransactional(readOnly = true)
public class ListCategoriesService implements ListCategoriesUseCase {

  private final CategoryRepository categoryRepository;

  @Override
  public PageResult<Category> listCategories(final int page, final int size) {
    return this.categoryRepository.findAllByDeletedFalse(page, size);
  }
}
