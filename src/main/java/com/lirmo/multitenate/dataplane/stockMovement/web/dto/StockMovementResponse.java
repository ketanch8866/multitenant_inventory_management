package com.lirmo.multitenate.dataplane.stockMovement.web.dto;

import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovementType;

import java.time.Instant;
import java.time.LocalDate;

public record StockMovementResponse(
    String id,
    String productId,
    StockMovementType typeMvt,
    int quantity,
    LocalDate dateMvt,
    String comment,
    String reversalOfMovementId,
    Instant createdAt,
    String createdBy
) {
}

