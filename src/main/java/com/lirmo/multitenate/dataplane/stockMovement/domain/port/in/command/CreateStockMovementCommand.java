package com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.command;

import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovementType;

import java.time.LocalDate;

public record CreateStockMovementCommand(
    String productId,
    StockMovementType typeMvt,
    int quantity,
    LocalDate dateMvt,
    String comment,
    String idempotencyKey,
    String createdBy
) {
}
