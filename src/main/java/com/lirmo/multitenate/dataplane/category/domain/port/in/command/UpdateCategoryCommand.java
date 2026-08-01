package com.lirmo.multitenate.dataplane.category.domain.port.in.command;

public record UpdateCategoryCommand(
    String categoryId,
    String name,
    String description,
    Long expectedVersion,
    String updatedBy
) {
}
