package com.lirmo.multitenate.dataplane.category.domain.port.in.usecases;

import com.lirmo.multitenate.dataplane.category.domain.model.Category;
import com.lirmo.multitenate.dataplane.category.domain.port.in.command.UpdateCategoryCommand;

public interface UpdateCategoryUseCase {
  Category updateCategory(UpdateCategoryCommand command);
}
