package com.lirmo.multitenate.dataplane.category.domain.port.in.usecases;

import com.lirmo.multitenate.dataplane.category.domain.model.Category;
import com.lirmo.multitenate.dataplane.category.domain.port.in.command.CreateCategoryCommand;

public interface CreateCategoryUseCase {
  Category createCategory(CreateCategoryCommand command);
}
