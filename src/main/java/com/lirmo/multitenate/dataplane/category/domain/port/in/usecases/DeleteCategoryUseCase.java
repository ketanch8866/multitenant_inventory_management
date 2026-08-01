package com.lirmo.multitenate.dataplane.category.domain.port.in.usecases;

public interface DeleteCategoryUseCase {
  void deleteCategory(String categoryId, String deletedBy);
}
