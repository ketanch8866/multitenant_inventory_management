package com.lirmo.multitenate.shared.response;


import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.http.HttpStatus;

import java.time.Instant;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(

    Instant timestamp,

    int status,

    boolean success,

    String message,

    T data,

    ApiError error

) {

  public ApiResponse {
    timestamp = timestamp == null ? Instant.now() : timestamp;
  }

  /* ---------- Success ---------- */

  public static <T> ApiResponse<T> ok(T data) {
    return ok(HttpStatus.OK, "Request completed successfully.",

        data);
  }

  public static <T> ApiResponse<T> ok(String message, T data) {
    return ok(HttpStatus.OK, message, data);
  }

  public static <T> ApiResponse<T> ok(HttpStatus status, String message, T data) {
    return new ApiResponse<>(
        null,
        status.value(),
        true,
        message,
        data,
        null
    );
  }

  /* ---------- Error ---------- */

  public static <T> ApiResponse<T> error(ApiError error) {
    return new ApiResponse<>(
        null,
        error.status(),
        false,
        error.message(),
        null,
        error
    );
  }
}
