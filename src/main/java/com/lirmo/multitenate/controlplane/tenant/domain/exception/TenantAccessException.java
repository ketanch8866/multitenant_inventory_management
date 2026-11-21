package com.lirmo.multitenate.controlplane.tenant.domain.exception;

/**
 * Preparing a tenant's database role failed.
 */
public final class TenantAccessException extends RuntimeException {

  public TenantAccessException(final String message, final Throwable cause) {
    super(message, cause);
  }
}
