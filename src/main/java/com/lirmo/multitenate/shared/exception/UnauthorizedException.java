package com.lirmo.multitenate.shared.exception;



public final class UnauthorizedException extends RuntimeException {

  public UnauthorizedException(final String message) {
    super(message);
  }

  public UnauthorizedException(final String message, final Throwable cause) {
    super(message, cause);
  }
}