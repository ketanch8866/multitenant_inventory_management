package com.lirmo.multitenate.controlplane.tenant.domain.exception;

import com.lirmo.multitenate.shared.exception.ServiceUnavailableException;

import java.time.Duration;

/**
 * Every connection this instance may hold to the tenant's database server is spoken for right now.
 */
public final class TenantPoolsBusyException extends ServiceUnavailableException {

  public TenantPoolsBusyException() {
    super("The database server is busy. Please retry shortly.", Duration.ofSeconds(1));
  }
}
