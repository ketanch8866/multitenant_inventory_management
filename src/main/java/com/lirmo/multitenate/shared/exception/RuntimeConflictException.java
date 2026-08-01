package com.lirmo.multitenate.shared.exception;


public class RuntimeConflictException extends RuntimeException {
  public RuntimeConflictException() {
  }

  public RuntimeConflictException(String message) {
    super(message);
  }
}