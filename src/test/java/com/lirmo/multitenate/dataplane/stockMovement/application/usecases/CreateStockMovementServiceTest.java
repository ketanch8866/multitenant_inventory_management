package com.lirmo.multitenate.dataplane.stockMovement.application.usecases;

import com.lirmo.multitenate.dataplane.product.application.usecases.support.ProductLookupHelper;
import com.lirmo.multitenate.dataplane.stockMovement.application.usecases.StockTestDoubles.InMemoryLedger;
import com.lirmo.multitenate.dataplane.stockMovement.application.usecases.StockTestDoubles.InMemoryLevels;
import com.lirmo.multitenate.dataplane.stockMovement.application.usecases.StockTestDoubles.InMemoryProducts;
import com.lirmo.multitenate.dataplane.stockMovement.application.usecases.support.StockLevelUpdater;
import com.lirmo.multitenate.dataplane.stockMovement.domain.exception.StockDomainException;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovementType;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.command.CreateStockMovementCommand;
import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CreateStockMovementServiceTest {

  private final InMemoryLedger ledger = new InMemoryLedger();
  private final InMemoryLevels levels = new InMemoryLevels();
  private final InMemoryProducts products = new InMemoryProducts();
  private final CreateStockMovementService service = new CreateStockMovementService(
      this.ledger, this.ledger, new StockLevelUpdater(this.levels), new ProductLookupHelper(this.products));

  CreateStockMovementServiceTest() {
    this.products.add("p1");
  }

  @Test
  void anInMovementIsRecordedAndRaisesTheLevel() {
    final StockMovement created = this.service.createStockMovement(command("p1", StockMovementType.IN, 5, "k1"));

    assertNotNull(created.getId());
    assertEquals(StockMovementType.IN, created.getTypeMvt());
    assertEquals(5, created.getQuantity());
    assertEquals("p1", created.getProductId());
    assertEquals("k1", created.getIdempotencyKey());
    assertEquals("user-1", created.getCreatedBy());
    assertEquals("a note", created.getComment());
    assertEquals(LocalDate.parse("2026-11-08"), created.getDateMvt());
    assertEquals(5, this.levels.availableQuantity("p1"));
    assertEquals(1, this.ledger.rows().size());
  }

  @Test
  void anOutMovementIsRecordedAndLowersTheLevel() {
    this.levels.set("p1", 10);

    this.service.createStockMovement(command("p1", StockMovementType.OUT, 4, "k1"));

    assertEquals(6, this.levels.availableQuantity("p1"));
    assertEquals(1, this.ledger.rows().size());
  }

  @Test
  void anOutMovementThatTakesExactlyWhatIsLeftIsAccepted() {
    this.levels.set("p1", 4);

    this.service.createStockMovement(command("p1", StockMovementType.OUT, 4, "k1"));

    assertEquals(0, this.levels.availableQuantity("p1"));
  }

  @Test
  void anOutMovementBeyondTheLevelIsRejectedAndSaysHowMuchIsAvailable() {
    this.levels.set("p1", 3);

    final StockDomainException rejected = assertThrows(StockDomainException.class,
        () -> this.service.createStockMovement(command("p1", StockMovementType.OUT, 4, "k1")));

    assertTrue(rejected.getMessage().contains("available=3"), rejected.getMessage());
    assertTrue(rejected.getMessage().contains("requested=4"), rejected.getMessage());
    assertEquals(3, this.levels.availableQuantity("p1"));
  }

  @Test
  void anOutMovementForAProductThatNeverHadStockIsRejected() {
    assertThrows(StockDomainException.class,
        () -> this.service.createStockMovement(command("p1", StockMovementType.OUT, 1, "k1")));
  }

  @Test
  void aRepeatedRequestReturnsTheFirstMovementAndTouchesNothing() {
    final StockMovement first = this.service.createStockMovement(command("p1", StockMovementType.IN, 5, "k1"));

    final StockMovement again = this.service.createStockMovement(command("p1", StockMovementType.IN, 5, "k1"));

    assertEquals(first.getId(), again.getId());
    assertEquals(5, this.levels.availableQuantity("p1"));
    assertEquals(1, this.ledger.rows().size());
    assertEquals(1, this.levels.increases());
  }

  @Test
  void aRequestThatLosesTheRaceToAnIdenticalOneReturnsTheWinnersMovement() {
    this.ledger.seed(StockTestDoubles.stored("winner", "p1", StockMovementType.IN, 5, "k1", null));
    this.ledger.hideNextLookup("k1");

    final StockMovement result = this.service.createStockMovement(command("p1", StockMovementType.IN, 5, "k1"));

    assertEquals("winner", result.getId());
    assertEquals(0, this.levels.increases(), "the winner's transaction applied the level, this one must not");
    assertEquals(1, this.ledger.rows().size());
  }

  @Test
  void aConflictWithNothingToReplayIsReportedLoudlyNotSwallowed() {
    this.ledger.refuseNextAppend();

    assertThrows(IllegalStateException.class,
        () -> this.service.createStockMovement(command("p1", StockMovementType.IN, 5, "k1")));
    assertEquals(0, this.levels.increases());
  }

  @Test
  void anUnknownProductIsNotFoundAndNothingIsWritten() {
    assertThrows(ResourceNotFoundException.class,
        () -> this.service.createStockMovement(command("nope", StockMovementType.IN, 5, "k1")));

    assertEquals(0, this.ledger.rows().size());
    assertEquals(0, this.levels.increases());
  }

  @Test
  void aMovementWithoutAQuantityIsRejectedBeforeAnythingIsWritten() {
    assertThrows(StockDomainException.class,
        () -> this.service.createStockMovement(command("p1", StockMovementType.IN, 0, "k1")));

    assertEquals(0, this.ledger.rows().size());
    assertEquals(0, this.levels.increases());
  }

  private static CreateStockMovementCommand command(
      final String productId, final StockMovementType type, final int quantity, final String key) {
    return new CreateStockMovementCommand(
        productId, type, quantity, LocalDate.parse("2026-11-08"), "a note", key, "user-1");
  }
}
