package com.lirmo.multitenate.dataplane.stockMovement.domain.model;

import com.lirmo.multitenate.dataplane.stockMovement.domain.exception.StockDomainException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class StockMovementTest {

  @Test
  void reversingAnInMovementGivesAnOutMovementOfTheSameQuantity() {
    final StockMovement reversal = movement(StockMovementType.IN, 7).reverse("typo", "k2", "admin");

    assertEquals(StockMovementType.OUT, reversal.getTypeMvt());
    assertEquals(7, reversal.getQuantity());
  }

  @Test
  void reversingAnOutMovementGivesAnInMovementOfTheSameQuantity() {
    final StockMovement reversal = movement(StockMovementType.OUT, 3).reverse("typo", "k2", "admin");

    assertEquals(StockMovementType.IN, reversal.getTypeMvt());
    assertEquals(3, reversal.getQuantity());
  }

  @Test
  void aReversalPointsBackAtTheMovementItCorrectsAndStaysOnTheSameProduct() {
    final StockMovement reversal = movement(StockMovementType.IN, 7).reverse("typo", "k2", "admin");

    assertEquals("m1", reversal.getReversalOfMovementId());
    assertEquals("p1", reversal.getProductId());
  }

  @Test
  void aReversalCarriesItsOwnKeyAuthorAndTheReasonAsItsComment() {
    final StockMovement reversal = movement(StockMovementType.IN, 7).reverse("entered twice", "k2", "admin");

    assertEquals("k2", reversal.getIdempotencyKey());
    assertEquals("admin", reversal.getCreatedBy());
    assertEquals("entered twice", reversal.getComment());
  }

  @Test
  void aReversalIsANewEntryNotACopyOfTheOriginal() {
    final StockMovement reversal = movement(StockMovementType.IN, 7).reverse("typo", "k2", "admin");

    assertNull(reversal.getId());
    assertNull(reversal.getVersion());
    assertEquals(Boolean.FALSE, reversal.getDeleted());
  }

  @Test
  void aWellFormedMovementIsValid() {
    assertDoesNotThrow(() -> movement(StockMovementType.IN, 1).validate());
  }

  @Test
  void aMovementNeedsATypeAPositiveQuantityAProductAndAnIdempotencyKey() {
    assertThrows(StockDomainException.class, () -> valid().toBuilder().typeMvt(null).build().validate());
    assertThrows(StockDomainException.class, () -> valid().toBuilder().quantity(0).build().validate());
    assertThrows(StockDomainException.class, () -> valid().toBuilder().quantity(-4).build().validate());
    assertThrows(StockDomainException.class, () -> valid().toBuilder().productId(null).build().validate());
    assertThrows(StockDomainException.class, () -> valid().toBuilder().productId(" ").build().validate());
    assertThrows(StockDomainException.class, () -> valid().toBuilder().idempotencyKey(null).build().validate());
    assertThrows(StockDomainException.class, () -> valid().toBuilder().idempotencyKey("  ").build().validate());
  }

  private static StockMovement movement(final StockMovementType type, final int quantity) {
    return valid().toBuilder().typeMvt(type).quantity(quantity).build();
  }

  private static StockMovement valid() {
    return StockMovement.builder().id("m1").typeMvt(StockMovementType.IN).quantity(5).dateMvt(LocalDate.parse("2026-11-01"))
        .productId("p1").idempotencyKey("k1").version(3L).createdBy("user-1").deleted(false).build();
  }
}
