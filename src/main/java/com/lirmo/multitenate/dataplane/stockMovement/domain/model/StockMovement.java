package com.lirmo.multitenate.dataplane.stockMovement.domain.model;

import com.lirmo.multitenate.dataplane.stockMovement.domain.exception.StockDomainException;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;

import java.time.Instant;
import java.time.LocalDate;


@Getter
@Builder(toBuilder = true)
@EqualsAndHashCode(of = "id")
public class StockMovement {

  private final String id;
  private final StockMovementType typeMvt;
  private final int quantity;
  private final LocalDate dateMvt;
  private final String comment;
  private final String productId;

  // Required. One per logical client request — lets CreateStockMovementService
  // detect "this exact request already succeeded" on a retry, instead of
  // creating a second, duplicate movement. See StockMovementRepository.findByIdempotencyKey.
  private final String idempotencyKey;

  // Null for a normal movement. Set only on a movement that exists to correct
  // a previous one (see reverse()) — points at the id of the movement it
  // corrects. A ledger entry is never edited or deleted after the fact;
  // mistakes are corrected by inserting a new, opposite-direction entry that
  // references the original, so the full history stays truthful and auditable.
  private final String reversalOfMovementId;

  private final Long version;

  private final Instant createdAt;
  private final String createdBy;
  private final Instant updatedAt;
  private final String updatedBy;
  private final Boolean deleted;

  // NOTE: there is deliberately no softDelete() here (unlike most other
  // entities in this codebase). A stock ledger must never let an entry
  // silently stop counting towards available quantity — that's exactly the
  // kind of "value moved, but there's no record of why" bug an immutable
  // ledger exists to prevent. To correct a mistake, create a reversal
  // instead (see ReverseStockMovementService) — that stays visible in the
  // history forever, with a reason, rather than vanishing.

  /**
   * Builds the compensating entry for this movement: same quantity,
   * opposite type, linked back via reversalOfMovementId. Does not persist —
   * the caller (ReverseStockMovementService) still goes through the normal
   * locked-availability-check path, since reversing an IN entry removes
   * stock and can legitimately fail if that stock is already gone.
   */
  public StockMovement reverse(final String reason, final String idempotencyKey, final String reversedBy) {
    return StockMovement.builder()
        .typeMvt(this.typeMvt == StockMovementType.IN ? StockMovementType.OUT : StockMovementType.IN)
        .quantity(this.quantity)
        .dateMvt(LocalDate.now())
        .comment(reason)
        .productId(this.productId)
        .reversalOfMovementId(this.id)
        .idempotencyKey(idempotencyKey)
        .createdBy(reversedBy)
        .deleted(false)
        .build();
  }

  public void validate() {
    if (this.typeMvt == null) {
      throw StockDomainException.missingType();
    }
    if (this.quantity <= 0) {
      throw StockDomainException.invalidQuantity();
    }
    if (this.productId == null || this.productId.isBlank()) {
      throw StockDomainException.missingProduct();
    }
    if (this.idempotencyKey == null || this.idempotencyKey.isBlank()) {
      throw StockDomainException.missingIdempotencyKey();
    }
  }
}