package com.lirmo.multitenate.dataplane.category.domain.port.in.usecases;

import com.lirmo.multitenate.dataplane.category.domain.model.Category;
import com.lirmo.multitenate.shared.models.PageResult;

public interface ListCategoriesUseCase {
  PageResult<Category> listCategories(int page, int size);
}
