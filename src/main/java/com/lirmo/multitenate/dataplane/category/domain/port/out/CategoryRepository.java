package com.lirmo.multitenate.dataplane.category.domain.port.out;

import com.lirmo.multitenate.dataplane.category.domain.model.Category;
import com.lirmo.multitenate.shared.models.PageResult;

import java.util.Optional;

public interface CategoryRepository {

  Category save(Category category);

  Optional<Category> findByIdAndDeletedFalse(String id);

  PageResult<Category> findAllByDeletedFalse(int page, int size);

  boolean existsByNameIgnoreCaseAndDeletedFalse(String name);
}
