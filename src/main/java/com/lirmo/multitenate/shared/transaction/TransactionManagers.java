package com.lirmo.multitenate.shared.transaction;

/** Bean names of the two transaction managers; the persistence configuration and the annotations share them. */
public final class TransactionManagers {

  public static final String MASTER = "masterTransactionManager";
  public static final String TENANT = "tenantTransactionManager";

  private TransactionManagers() {
  }
}
