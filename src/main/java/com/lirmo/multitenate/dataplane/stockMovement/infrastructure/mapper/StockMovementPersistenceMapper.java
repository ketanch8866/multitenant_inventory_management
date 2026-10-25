package com.lirmo.multitenate.dataplane.stockMovement.infrastructure.mapper;

import com.lirmo.multitenate.dataplane.product.infrastructure.entity.ProductEntity;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.dataplane.stockMovement.infrastructure.entity.StockMovementEntity;
import org.springframework.stereotype.Component;

@Component
public class StockMovementPersistenceMapper {

  public StockMovementEntity toEntity(final StockMovement movement) {
    if (movement == null) {
      return null;
    }
    return StockMovementEntity.builder()
        .id(movement.getId())
        .typeMvt(movement.getTypeMvt())
        .quantity(movement.getQuantity())
        .dateMvt(movement.getDateMvt())
        .comment(movement.getComment())
        .idempotencyKey(movement.getIdempotencyKey())
        .reversalOfMovementId(movement.getReversalOfMovementId())
        .product(ProductEntity.builder().id(movement.getProductId()).build())
        .version(movement.getVersion())
        .createdAt(movement.getCreatedAt())
        .createdBy(movement.getCreatedBy())
        .updatedAt(movement.getUpdatedAt())
        .updatedBy(movement.getUpdatedBy())
        .deleted(movement.getDeleted())
        .build();
  }

  public StockMovement toDomain(final StockMovementEntity entity) {
    if (entity == null) {
      return null;
    }
    return StockMovement.builder()
        .id(entity.getId())
        .typeMvt(entity.getTypeMvt())
        .quantity(entity.getQuantity())
        .dateMvt(entity.getDateMvt())
        .comment(entity.getComment())
        .idempotencyKey(entity.getIdempotencyKey())
        .reversalOfMovementId(entity.getReversalOfMovementId())
        .productId(entity.getProduct().getId())
        .version(entity.getVersion())
        .createdAt(entity.getCreatedAt())
        .createdBy(entity.getCreatedBy())
        .updatedAt(entity.getUpdatedAt())
        .updatedBy(entity.getUpdatedBy())
        .deleted(entity.getDeleted())
        .build();
  }
}
