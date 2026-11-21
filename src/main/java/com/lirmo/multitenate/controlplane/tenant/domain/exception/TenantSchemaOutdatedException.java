package com.lirmo.multitenate.controlplane.tenant.domain.exception;

import com.lirmo.multitenate.shared.exception.ServiceUnavailableException;

import java.time.Duration;

/** The tenant's database is behind the schema this code needs; the migrator will catch it up. */
public final class TenantSchemaOutdatedException extends ServiceUnavailableException {

  public TenantSchemaOutdatedException(final Duration retryAfter) {
    super("The tenant's database is being updated. Please retry shortly.", retryAfter);
  }
}
