package com.lirmo.multitenate.dataplane.stockMovement.application.usecases;

import com.lirmo.multitenate.dataplane.stockMovement.application.usecases.StockTestDoubles.InMemoryLevels;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GetAvailableQuantityServiceTest {

  private final InMemoryLevels levels = new InMemoryLevels();
  private final GetAvailableQuantityService service = new GetAvailableQuantityService(this.levels);

  @Test
  void returnsTheLevelOfTheProduct() {
    this.levels.set("p1", 42);

    assertEquals(42, this.service.getAvailableQuantity("p1"));
  }

  @Test
  void aProductThatNeverHadStockHasNone() {
    assertEquals(0, this.service.getAvailableQuantity("p1"));
  }

  @Test
  void eachProductHasItsOwnLevel() {
    this.levels.set("p1", 1);
    this.levels.set("p2", 2);

    assertEquals(1, this.service.getAvailableQuantity("p1"));
    assertEquals(2, this.service.getAvailableQuantity("p2"));
  }
}
