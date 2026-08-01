package com.lirmo.multitenate.dataplane.category.infrastructure.mapper;

import com.lirmo.multitenate.dataplane.category.domain.model.Category;
import com.lirmo.multitenate.dataplane.category.infrastructure.entity.CategoryEntity;
import org.springframework.stereotype.Component;


@Component
public class CategoryPersistenceMapper {

  public CategoryEntity toEntity(final Category category) {
    if (category == null) {
      return null;
    }
    return CategoryEntity.builder()
        .id(category.getId())
        .name(category.getName())
        .description(category.getDescription())
        .version(category.getVersion())
        .createdAt(category.getCreatedAt())
        .createdBy(category.getCreatedBy())
        .updatedAt(category.getUpdatedAt())
        .updatedBy(category.getUpdatedBy())
        .deleted(category.getDeleted())
        .build();
  }

  public Category toDomain(final CategoryEntity entity) {
    if (entity == null) {
      return null;
    }
    return Category.builder()
        .id(entity.getId())
        .name(entity.getName())
        .description(entity.getDescription())
        .version(entity.getVersion())
        .createdAt(entity.getCreatedAt())
        .createdBy(entity.getCreatedBy())
        .updatedAt(entity.getUpdatedAt())
        .updatedBy(entity.getUpdatedBy())
        .deleted(entity.getDeleted())
        .build();
  }
}
