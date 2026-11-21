package com.lirmo.multitenate.shared.transaction;

import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Spring must resolve each composed annotation to the right transaction manager and keep the readOnly alias. */
class TransactionalAnnotationsTest {

  @TenantTransactional
  static class TenantWrite {
  }

  @TenantTransactional(readOnly = true)
  static class TenantRead {
  }

  @ControlPlaneTransactional
  static class ControlPlaneWrite {
  }

  @ControlPlaneTransactional(readOnly = true)
  static class ControlPlaneRead {
  }

  @Test
  void aTenantTransactionUsesTheTenantTransactionManager() {
    final Transactional transaction = merged(TenantWrite.class);

    assertEquals(TransactionManagers.TENANT, transaction.transactionManager());
    assertFalse(transaction.readOnly());
  }

  @Test
  void aReadOnlyTenantTransactionStaysOnTheTenantManager() {
    final Transactional transaction = merged(TenantRead.class);

    assertEquals(TransactionManagers.TENANT, transaction.transactionManager());
    assertTrue(transaction.readOnly());
  }

  @Test
  void aControlPlaneTransactionUsesTheMasterTransactionManager() {
    final Transactional transaction = merged(ControlPlaneWrite.class);

    assertEquals(TransactionManagers.MASTER, transaction.transactionManager());
    assertFalse(transaction.readOnly());
  }

  @Test
  void aReadOnlyControlPlaneTransactionStaysOnTheMasterManager() {
    final Transactional transaction = merged(ControlPlaneRead.class);

    assertEquals(TransactionManagers.MASTER, transaction.transactionManager());
    assertTrue(transaction.readOnly());
    assertNotEquals(TransactionManagers.TENANT, transaction.transactionManager());
  }

  private static Transactional merged(final Class<?> type) {
    return AnnotatedElementUtils.findMergedAnnotation(type, Transactional.class);
  }
}
