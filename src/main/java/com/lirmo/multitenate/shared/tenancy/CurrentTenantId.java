package com.lirmo.multitenate.shared.tenancy;

/** The tenant the running request belongs to, for code that has to name it in SQL it writes itself. */
@FunctionalInterface
public interface CurrentTenantId {

  /** Fails closed: there is no default tenant. */
  String require();
}
