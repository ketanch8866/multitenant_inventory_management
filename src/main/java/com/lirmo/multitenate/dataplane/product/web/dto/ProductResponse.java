package com.lirmo.multitenate.dataplane.product.web.dto;

import java.math.BigDecimal;
import java.time.Instant;


public record ProductResponse(
    String id,
    String name,
    String reference,
    String description,
    Integer alertThreshold,
    BigDecimal price,
    String categoryId,
    String categoryName,
    int availableQuantity,
    Long version,
    Instant createdAt,
    Instant updatedAt
) {
}
