package com.lirmo.multitenate.controlplane.tenant.domain.model;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DbNameTest {

  private static final String KEY = "0123456789abcdef0123456789abcdef";

  @Test
  void aTenantDatabaseIsNamedAfterItsKeyAndNothingElse() {
    assertEquals("tenant_" + KEY, DbName.fromKey(KEY).getValue());
  }

  @Test
  void aKeyThatCouldBreakTheNameIsRefused() {
    assertThrows(TenantDomainException.class, () -> DbName.fromKey("ABC"));
    assertThrows(TenantDomainException.class, () -> DbName.fromKey("a-b"));
    assertThrows(TenantDomainException.class, () -> DbName.fromKey("a b"));
    assertThrows(TenantDomainException.class, () -> DbName.fromKey("x\"; DROP DATABASE postgres; --"));
  }

  @Test
  void anEmptyKeyAndAKeyThatMakesTheNameTooLongAreRefused() {
    assertThrows(TenantDomainException.class, () -> DbName.fromKey(""));
    assertThrows(TenantDomainException.class, () -> DbName.fromKey("a".repeat(56)));
  }

  @Test
  void theNamesOfTenantsThatAlreadyExistStillCount() {
    assertEquals("tenant_acme_trading", DbName.ofRaw("tenant_acme_trading").getValue());
  }

  @Test
  void onlyTheNamesTheWorkerGivesAreOpaque() {
    assertTrue(DbName.fromKey(KEY).isOpaque());
    assertFalse(DbName.ofRaw("tenant_acme_trading").isOpaque());
    assertFalse(DbName.ofRaw("tenant_" + "a".repeat(31)).isOpaque());
    assertFalse(DbName.ofRaw("tenant_" + "a".repeat(33)).isOpaque());
    assertFalse(DbName.ofRaw("tenant_" + "g".repeat(32)).isOpaque());
  }
}
