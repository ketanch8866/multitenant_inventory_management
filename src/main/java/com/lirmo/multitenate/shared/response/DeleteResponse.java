package com.lirmo.multitenate.shared.response;

import java.time.Instant;

public record DeleteResponse(
    String id,
    String message,
    Instant deletedAt,
    String deletedBy
) {
  public static DeleteResponse of(
      final String id,
      final Instant deletedAt,
      final String deletedBy
  ) {
    return of(id, deletedAt, deletedBy, "Resource deleted successfully.");
  }

  public static DeleteResponse of(
      final String id,
      final Instant deletedAt,
      final String deletedBy,
      final String message
  ) {
    return new DeleteResponse(id, message, deletedAt, deletedBy);
  }
}
