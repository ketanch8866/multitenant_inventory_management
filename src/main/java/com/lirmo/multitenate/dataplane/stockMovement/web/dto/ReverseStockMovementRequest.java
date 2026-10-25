package com.lirmo.multitenate.dataplane.stockMovement.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReverseStockMovementRequest(
    @NotBlank @Size(max = 2000) String reason
) {
}