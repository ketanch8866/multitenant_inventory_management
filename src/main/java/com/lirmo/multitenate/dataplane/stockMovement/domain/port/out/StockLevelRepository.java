package com.lirmo.multitenate.dataplane.stockMovement.domain.port.out;

public interface StockLevelRepository {

  /** Units on hand; zero for a product that has never had stock. */
  int availableQuantity(String productId);

  void increase(String productId, int quantity);

  /**
   * Takes {@code quantity} off the level in one atomic step, or changes nothing and returns false when fewer than
   * that are on hand. Concurrent callers cannot take the same units twice.
   */
  boolean decreaseIfAvailable(String productId, int quantity);
}
