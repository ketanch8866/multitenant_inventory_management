package com.lirmo.multitenate.shared.response;


import com.lirmo.multitenate.shared.models.PageResult;

import java.util.List;

public record PagedResponse<T>(
    List<T> content,
    int page,
    int size,
    long totalElements,
    int totalPages
) {
  public static <D, T> PagedResponse<D> from(final PageResult<T> result, final java.util.function.Function<T, D> mapper) {
    return new PagedResponse<>(
        result.content().stream().map(mapper).toList(),
        result.page(),
        result.size(),
        result.totalElements(),
        result.totalPages()
    );
  }
}
