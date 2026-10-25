package com.lirmo.multitenate.dataplane.stockMovement.web.mapper;

import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.command.CreateStockMovementCommand;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.command.ReverseStockMovementCommand;
import com.lirmo.multitenate.dataplane.stockMovement.web.dto.CreateStockMovementRequest;
import com.lirmo.multitenate.dataplane.stockMovement.web.dto.ReverseStockMovementRequest;
import com.lirmo.multitenate.dataplane.stockMovement.web.dto.StockMovementResponse;
import org.springframework.stereotype.Component;

@Component
public class StockMovementWebMapper {

  public CreateStockMovementCommand toCommand(final CreateStockMovementRequest request, final String productId,
                                              final String idempotencyKey, final String createdBy) {
    return new CreateStockMovementCommand(
        productId, request.typeMvt(), request.quantity(), request.dateMvt(), request.comment(),
        idempotencyKey, createdBy);
  }

  public ReverseStockMovementCommand toCommand(final ReverseStockMovementRequest request, final String stockMovementId,
                                               final String idempotencyKey, final String createdBy) {
    return new ReverseStockMovementCommand(stockMovementId, request.reason(), idempotencyKey, createdBy);
  }

  public StockMovementResponse toResponse(final StockMovement movement) {
    return new StockMovementResponse(
        movement.getId(), movement.getProductId(), movement.getTypeMvt(), movement.getQuantity(),
        movement.getDateMvt(), movement.getComment(), movement.getReversalOfMovementId(),
        movement.getCreatedAt(), movement.getCreatedBy());
  }
}
