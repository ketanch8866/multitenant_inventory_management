package com.lirmo.multitenate.dataplane.stockMovement.web.dto;

import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovementType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record CreateStockMovementRequest(
    @NotNull StockMovementType typeMvt,
    @NotNull @Positive Integer quantity,
    @NotNull LocalDate dateMvt,
    @Size(max = 2000) String comment
) {
}
