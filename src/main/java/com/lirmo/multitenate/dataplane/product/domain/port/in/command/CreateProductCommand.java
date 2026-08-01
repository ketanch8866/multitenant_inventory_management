package com.lirmo.multitenate.dataplane.product.domain.port.in.command;

import com.lirmo.multitenate.dataplane.product.domain.model.Money;

public record CreateProductCommand(
    String name,
    String reference,
    String description,
    Integer alertThreshold,
    Money price,
    String categoryId,
    String createdBy
) {
}
