package com.lirmo.multitenate.dataplane.stockMovement.application.usecases;

import com.lirmo.multitenate.dataplane.product.application.usecases.support.ProductLookupHelper;
import com.lirmo.multitenate.dataplane.stockMovement.application.usecases.StockTestDoubles.InMemoryLedger;
import com.lirmo.multitenate.dataplane.stockMovement.application.usecases.StockTestDoubles.InMemoryLevels;
import com.lirmo.multitenate.dataplane.stockMovement.application.usecases.StockTestDoubles.InMemoryProducts;
import com.lirmo.multitenate.dataplane.stockMovement.application.usecases.support.StockLevelUpdater;
import com.lirmo.multitenate.dataplane.stockMovement.domain.exception.StockDomainException;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovementType;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.command.ReverseStockMovementCommand;
import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReverseStockMovementServiceTest {

  private final InMemoryLedger ledger = new InMemoryLedger();
  private final InMemoryLevels levels = new InMemoryLevels();
  private final InMemoryProducts products = new InMemoryProducts();
  private final ReverseStockMovementService service = new ReverseStockMovementService(
      this.ledger, this.ledger, new StockLevelUpdater(this.levels), new ProductLookupHelper(this.products));

  ReverseStockMovementServiceTest() {
    this.products.add("p1");
  }

  @Test
  void reversingAnInMovementTakesItsQuantityOffTheLevel() {
    this.ledger.seed(StockTestDoubles.stored("m1", "p1", StockMovementType.IN, 10, "orig", null));
    this.levels.set("p1", 10);

    final StockMovement reversal = this.service.reverseStockMovement(command("m1", "r1"));

    assertEquals(StockMovementType.OUT, reversal.getTypeMvt());
    assertEquals("m1", reversal.getReversalOfMovementId());
    assertEquals(10, reversal.getQuantity());
    assertEquals("entered by mistake", reversal.getComment());
    assertEquals("admin-1", reversal.getCreatedBy());
    assertEquals("r1", reversal.getIdempotencyKey());
    assertEquals(0, this.levels.availableQuantity("p1"));
  }

  @Test
  void reversingAnOutMovementPutsItsQuantityBack() {
    this.ledger.seed(StockTestDoubles.stored("m2", "p1", StockMovementType.OUT, 4, "orig", null));
    this.levels.set("p1", 6);

    final StockMovement reversal = this.service.reverseStockMovement(command("m2", "r1"));

    assertEquals(StockMovementType.IN, reversal.getTypeMvt());
    assertEquals(10, this.levels.availableQuantity("p1"));
  }

  @Test
  void reversingAnInMovementWhoseStockIsAlreadyGoneIsRejected() {
    this.ledger.seed(StockTestDoubles.stored("m1", "p1", StockMovementType.IN, 10, "orig", null));
    this.levels.set("p1", 4);

    final StockDomainException rejected = assertThrows(StockDomainException.class,
        () -> this.service.reverseStockMovement(command("m1", "r1")));

    assertTrue(rejected.getMessage().contains("available=4"), rejected.getMessage());
    assertEquals(4, this.levels.availableQuantity("p1"));
  }

  @Test
  void anUnknownMovementIsNotFound() {
    assertThrows(ResourceNotFoundException.class, () -> this.service.reverseStockMovement(command("nope", "r1")));
  }

  @Test
  void aMovementWhoseProductIsGoneIsNotFound() {
    this.ledger.seed(StockTestDoubles.stored("m9", "gone", StockMovementType.IN, 1, "orig", null));

    assertThrows(ResourceNotFoundException.class, () -> this.service.reverseStockMovement(command("m9", "r1")));
    assertEquals(1, this.ledger.rows().size());
  }

  @Test
  void aReversalCannotBeReversed() {
    this.ledger.seed(StockTestDoubles.stored("m1", "p1", StockMovementType.IN, 10, "orig", null));
    this.ledger.seed(StockTestDoubles.stored("rev", "p1", StockMovementType.OUT, 10, "r0", "m1"));

    final StockDomainException rejected = assertThrows(StockDomainException.class,
        () -> this.service.reverseStockMovement(command("rev", "r1")));

    assertTrue(rejected.getMessage().contains("itself a reversal"), rejected.getMessage());
  }

  @Test
  void aMovementThatIsAlreadyReversedIsRejected() {
    this.ledger.seed(StockTestDoubles.stored("m1", "p1", StockMovementType.IN, 10, "orig", null));
    this.ledger.seed(StockTestDoubles.stored("rev", "p1", StockMovementType.OUT, 10, "r0", "m1"));

    final StockDomainException rejected = assertThrows(StockDomainException.class,
        () -> this.service.reverseStockMovement(command("m1", "r1")));

    assertTrue(rejected.getMessage().contains("already been reversed"), rejected.getMessage());
    assertEquals(0, this.levels.decreaseAttempts());
  }

  @Test
  void aRepeatedRequestReturnsTheFirstReversalAndTouchesNothing() {
    this.ledger.seed(StockTestDoubles.stored("m1", "p1", StockMovementType.IN, 10, "orig", null));
    this.levels.set("p1", 10);
    final StockMovement first = this.service.reverseStockMovement(command("m1", "r1"));

    final StockMovement again = this.service.reverseStockMovement(command("m1", "r1"));

    assertEquals(first.getId(), again.getId());
    assertEquals(0, this.levels.availableQuantity("p1"));
    assertEquals(1, this.levels.decreaseAttempts());
    assertEquals(2, this.ledger.rows().size());
  }

  @Test
  void aRequestThatLosesTheRaceToAnotherReversalIsTurnedIntoAlreadyReversed() {
    this.ledger.seed(StockTestDoubles.stored("m1", "p1", StockMovementType.IN, 10, "orig", null));
    this.ledger.seed(StockTestDoubles.stored("rev", "p1", StockMovementType.OUT, 10, "other-key", "m1"));
    this.ledger.hideNextReversalCheck();

    final StockDomainException rejected = assertThrows(StockDomainException.class,
        () -> this.service.reverseStockMovement(command("m1", "r1")));

    assertTrue(rejected.getMessage().contains("already been reversed"), rejected.getMessage());
    assertEquals(0, this.levels.decreaseAttempts(), "the winner applied the level, this one must not");
    assertEquals(2, this.ledger.rows().size());
  }

  @Test
  void aRequestThatLosesTheRaceToAnIdenticalOneReturnsTheWinnersReversal() {
    this.ledger.seed(StockTestDoubles.stored("m1", "p1", StockMovementType.IN, 10, "orig", null));
    this.ledger.seed(StockTestDoubles.stored("rev", "p1", StockMovementType.OUT, 10, "r1", "m1"));
    this.ledger.hideNextReversalCheck();
    this.ledger.hideNextLookup("r1");

    final StockMovement result = this.service.reverseStockMovement(command("m1", "r1"));

    assertEquals("rev", result.getId());
    assertEquals(0, this.levels.decreaseAttempts());
  }

  private static ReverseStockMovementCommand command(final String movementId, final String key) {
    return new ReverseStockMovementCommand(movementId, "entered by mistake", key, "admin-1");
  }
}
