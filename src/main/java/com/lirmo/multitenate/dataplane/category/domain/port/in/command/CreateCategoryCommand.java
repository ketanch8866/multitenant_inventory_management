package com.lirmo.multitenate.dataplane.category.domain.port.in.command;

public record CreateCategoryCommand(
    String name,
    String description,
    String createdBy
) {
}
