package com.lirmo.multitenate.controlplane.tenant.domain.port.out;

@FunctionalInterface
public interface DbPasswordGenerator {

  /** A new random password made only of characters that need no escaping in SQL. */
  String next();
}
