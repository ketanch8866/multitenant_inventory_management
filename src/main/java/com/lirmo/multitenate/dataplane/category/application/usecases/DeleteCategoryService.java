package com.lirmo.multitenate.dataplane.category.application.usecases;

import com.lirmo.multitenate.dataplane.category.application.usecases.support.CategoryLookupHelper;
import com.lirmo.multitenate.dataplane.category.domain.model.Category;
import com.lirmo.multitenate.dataplane.category.domain.port.in.usecases.DeleteCategoryUseCase;
import com.lirmo.multitenate.dataplane.category.domain.port.out.CategoryRepository;
import com.lirmo.multitenate.shared.transaction.TenantTransactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
@TenantTransactional
public class DeleteCategoryService implements DeleteCategoryUseCase {

  private final CategoryLookupHelper lookupHelper;
  private final CategoryRepository categoryRepository;

  @Override
  public void deleteCategory(final String categoryId, final String deletedBy) {
    final Category category = this.lookupHelper.requireCategory(categoryId);
    this.categoryRepository.save(category.softDelete(deletedBy));
    log.info("Category soft-deleted - id: {}, deletedBy: {}", categoryId, deletedBy);
  }
}
