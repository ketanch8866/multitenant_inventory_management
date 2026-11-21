package com.lirmo.multitenate.shared.exception;

import java.time.Duration;

/**
 * Something the caller cannot fix and that will pass by itself: answered with 503 and a Retry-After header.
 */
public abstract class ServiceUnavailableException extends RuntimeException {

  private final int retryAfterSeconds;

  protected ServiceUnavailableException(final String message, final Duration retryAfter) {
    super(message);
    this.retryAfterSeconds = (int) Math.min(Math.max(1L, retryAfter.toSeconds()), Integer.MAX_VALUE);
  }

  public int getRetryAfterSeconds() {
    return this.retryAfterSeconds;
  }
}
