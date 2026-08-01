package com.lirmo.multitenate.dataplane.product.domain.port.in.command;

import com.lirmo.multitenate.dataplane.product.domain.model.Money;

public record UpdateProductCommand(
    String productId,
    String name,
    String reference,
    String description,
    Integer alertThreshold,
    Money price,
    String categoryId,
    Long expectedVersion,
    String updatedBy
) {
}
