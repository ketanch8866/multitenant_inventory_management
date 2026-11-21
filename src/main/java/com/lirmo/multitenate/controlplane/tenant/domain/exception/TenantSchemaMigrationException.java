package com.lirmo.multitenate.controlplane.tenant.domain.exception;

public final class TenantSchemaMigrationException extends RuntimeException {

  public TenantSchemaMigrationException(final String message) {
    super(message);
  }

  public TenantSchemaMigrationException(final String message, final Throwable cause) {
    super(message, cause);
  }
}
