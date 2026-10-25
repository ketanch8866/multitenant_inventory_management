package com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.command;


public record ReverseStockMovementCommand(
    String stockMovementId,
    String reason,
    String idempotencyKey,
    String createdBy
) {
}