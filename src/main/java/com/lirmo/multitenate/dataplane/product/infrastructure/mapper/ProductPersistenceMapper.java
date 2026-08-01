package com.lirmo.multitenate.dataplane.product.infrastructure.mapper;

import com.lirmo.multitenate.dataplane.category.infrastructure.entity.CategoryEntity;
import com.lirmo.multitenate.dataplane.product.domain.model.Product;
import com.lirmo.multitenate.dataplane.product.infrastructure.entity.ProductEntity;
import org.springframework.stereotype.Component;

@Component
public class ProductPersistenceMapper {

  public ProductEntity toEntity(final Product product) {
    if (product == null) {
      return null;
    }
    return ProductEntity.builder()
        .id(product.getId())
        .name(product.getName())
        .reference(product.getReference())
        .description(product.getDescription())
        .alertThreshold(product.getAlertThreshold())
        .price(product.getPrice())
        .category(product.getCategoryId() == null ? null : CategoryEntity.builder().id(product.getCategoryId()).build())
        .version(product.getVersion())
        .createdAt(product.getCreatedAt())
        .createdBy(product.getCreatedBy())
        .updatedAt(product.getUpdatedAt())
        .updatedBy(product.getUpdatedBy())
        .deleted(product.getDeleted())
        .build();
  }

  public Product toDomain(final ProductEntity entity) {
    if (entity == null) {
      return null;
    }
    return Product.builder()
        .id(entity.getId())
        .name(entity.getName())
        .reference(entity.getReference())
        .description(entity.getDescription())
        .alertThreshold(entity.getAlertThreshold())
        .price(entity.getPrice())
        .categoryId(entity.getCategory() == null ? null : entity.getCategory().getId())
        .version(entity.getVersion())
        .createdAt(entity.getCreatedAt())
        .createdBy(entity.getCreatedBy())
        .updatedAt(entity.getUpdatedAt())
        .updatedBy(entity.getUpdatedBy())
        .deleted(entity.getDeleted())
        .build();
  }
}
