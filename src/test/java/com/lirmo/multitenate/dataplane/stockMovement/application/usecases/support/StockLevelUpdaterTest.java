package com.lirmo.multitenate.dataplane.stockMovement.application.usecases.support;

import com.lirmo.multitenate.dataplane.stockMovement.domain.exception.StockDomainException;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovementType;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.out.StockLevelRepository;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StockLevelUpdaterTest {

  private final RecordingLevels levels = new RecordingLevels();
  private final StockLevelUpdater updater = new StockLevelUpdater(this.levels);

  @Test
  void anInMovementRaisesTheLevelByItsQuantity() {
    this.updater.apply(movement(StockMovementType.IN, 7));

    assertEquals(List.of("increase p1 7"), this.levels.calls);
  }

  @Test
  void anOutMovementLowersTheLevelByItsQuantity() {
    this.levels.available = 10;

    this.updater.apply(movement(StockMovementType.OUT, 7));

    assertEquals(List.of("decrease p1 7"), this.levels.calls);
  }

  @Test
  void anOutMovementThatDoesNotFitIsRejectedWithTheAmountThatIsThere() {
    this.levels.available = 3;

    final StockDomainException rejected =
        assertThrows(StockDomainException.class, () -> this.updater.apply(movement(StockMovementType.OUT, 7)));

    assertTrue(rejected.getMessage().contains("available=3"), rejected.getMessage());
    assertTrue(rejected.getMessage().contains("requested=7"), rejected.getMessage());
  }

  @Test
  void aRejectedOutMovementNeverRaisesTheLevel() {
    this.levels.available = 3;

    assertThrows(StockDomainException.class, () -> this.updater.apply(movement(StockMovementType.OUT, 7)));

    assertTrue(this.levels.calls.stream().noneMatch(call -> call.startsWith("increase")), this.levels.calls.toString());
  }

  private static StockMovement movement(final StockMovementType type, final int quantity) {
    return StockMovement.builder().id("m1").typeMvt(type).quantity(quantity).productId("p1")
        .idempotencyKey("k1").createdBy("u").deleted(false).build();
  }

  private static final class RecordingLevels implements StockLevelRepository {
    private final List<String> calls = new ArrayList<>();
    private int available;

    @Override
    public int availableQuantity(final String productId) {
      return this.available;
    }

    @Override
    public void increase(final String productId, final int quantity) {
      this.calls.add("increase " + productId + " " + quantity);
    }

    @Override
    public boolean decreaseIfAvailable(final String productId, final int quantity) {
      if (this.available < quantity) {
        return false;
      }
      this.calls.add("decrease " + productId + " " + quantity);
      return true;
    }
  }
}
