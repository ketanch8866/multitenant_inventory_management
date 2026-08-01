package com.lirmo.multitenate.dataplane.category.domain.port.in.usecases;

import com.lirmo.multitenate.dataplane.category.domain.model.Category;

public interface GetCategoryUseCase {
  Category getCategory(String categoryId);
}
