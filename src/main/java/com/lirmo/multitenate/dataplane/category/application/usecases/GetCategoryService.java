package com.lirmo.multitenate.dataplane.category.application.usecases;

import com.lirmo.multitenate.dataplane.category.application.usecases.support.CategoryLookupHelper;
import com.lirmo.multitenate.dataplane.category.domain.model.Category;
import com.lirmo.multitenate.dataplane.category.domain.port.in.usecases.GetCategoryUseCase;
import com.lirmo.multitenate.shared.transaction.TenantTransactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@TenantTransactional(readOnly = true)
public class GetCategoryService implements GetCategoryUseCase {

  private final CategoryLookupHelper lookupHelper;

  @Override
  public Category getCategory(final String categoryId) {
    return this.lookupHelper.requireCategory(categoryId);
  }
}
