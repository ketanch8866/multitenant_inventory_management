package com.lirmo.multitenate.dataplane.category.web.dto;

import java.time.Instant;

public record CategoryResponse(
    String id,
    String name,
    String description,
    Long version,
    Instant createdAt,
    Instant updatedAt
) {
}
