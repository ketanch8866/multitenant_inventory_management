package com.lirmo.multitenate.shared.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(

    Instant timestamp,

    int status,

    String error,

    String message,

    String path,

    List<String> details

) {

  public ApiError {
    timestamp = timestamp == null ? Instant.now() : timestamp;
    details = details == null || details.isEmpty()
        ? null
        : List.copyOf(details);
  }

  public static ApiError of(
      HttpStatus status,
      String message,
      String path
  ) {
    return new ApiError(
        null,
        status.value(),
        status.getReasonPhrase(),
        message,
        path,
        null
    );
  }

  public static ApiError of(
      HttpStatus status,
      String message,
      String path,
      List<String> details
  ) {
    return new ApiError(
        null,
        status.value(),
        status.getReasonPhrase(),
        message,
        path,
        details
    );
  }
}