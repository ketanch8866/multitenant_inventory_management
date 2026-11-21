package com.lirmo.multitenate.dataplane.stockMovement.domain.port.out;

import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;

import java.util.Optional;

/** The only way a movement enters the ledger. There is no update and no delete: the ledger is append-only. */
public interface StockMovementAppender {

  /**
   * Appends the movement unless a unique constraint says an equivalent one is already there (same idempotency key, or
   * the same movement already reversed). Returns the stored movement, or empty when nothing was added.
   */
  Optional<StockMovement> appendIfAbsent(StockMovement movement);
}
