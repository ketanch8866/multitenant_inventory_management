package com.lirmo.multitenate.dataplane.stockMovement.application.usecases;

import com.lirmo.multitenate.dataplane.product.domain.model.Money;
import com.lirmo.multitenate.dataplane.product.domain.model.Product;
import com.lirmo.multitenate.dataplane.product.domain.port.out.ProductRepository;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovementType;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.out.StockLevelRepository;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.out.StockMovementAppender;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.out.StockMovementRepository;
import com.lirmo.multitenate.shared.models.PageResult;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * In-memory stand-ins that obey the same rules as the database: one movement per idempotency key, one reversal per
 * movement, and a level that only goes down when enough is there. They cannot undo a half-done transaction, which is
 * what the integration tests against PostgreSQL are for.
 */
final class StockTestDoubles {

  static final Instant STORED_AT = Instant.parse("2026-11-08T10:00:00Z");

  private StockTestDoubles() {
  }

  static StockMovement stored(
      final String id, final String productId, final StockMovementType type, final int quantity,
      final String idempotencyKey, final String reversalOf) {
    return StockMovement.builder()
        .id(id).typeMvt(type).quantity(quantity).dateMvt(LocalDate.parse("2026-11-01")).productId(productId)
        .idempotencyKey(idempotencyKey).reversalOfMovementId(reversalOf).version(0L).createdAt(STORED_AT)
        .createdBy("user-1").deleted(false).build();
  }

  static final class InMemoryLedger implements StockMovementRepository, StockMovementAppender {

    private final List<StockMovement> rows = new CopyOnWriteArrayList<>();
    private final Set<String> hiddenLookups = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean hideReversalCheck = new AtomicBoolean();
    private final AtomicBoolean refuseNextAppend = new AtomicBoolean();
    private final AtomicInteger sequence = new AtomicInteger();

    List<StockMovement> rows() {
      return List.copyOf(this.rows);
    }

    void seed(final StockMovement movement) {
      this.rows.add(movement);
    }

    /** The next lookup of this key finds nothing, as if the other request had not committed yet. */
    void hideNextLookup(final String idempotencyKey) {
      this.hiddenLookups.add(idempotencyKey);
    }

    void hideNextReversalCheck() {
      this.hideReversalCheck.set(true);
    }

    void refuseNextAppend() {
      this.refuseNextAppend.set(true);
    }

    @Override
    public Optional<StockMovement> findByIdempotencyKey(final String idempotencyKey) {
      if (this.hiddenLookups.remove(idempotencyKey)) {
        return Optional.empty();
      }
      return this.rows.stream().filter(row -> row.getIdempotencyKey().equals(idempotencyKey)).findFirst();
    }

    @Override
    public Optional<StockMovement> findByIdAndDeletedFalse(final String id) {
      return this.rows.stream().filter(row -> id.equals(row.getId())).findFirst();
    }

    @Override
    public boolean existsByReversalOfMovementId(final String movementId) {
      if (this.hideReversalCheck.getAndSet(false)) {
        return false;
      }
      return this.rows.stream().anyMatch(row -> movementId.equals(row.getReversalOfMovementId()));
    }

    @Override
    public PageResult<StockMovement> findAllByProductIdAndDeletedFalse(final String productId, final int page, final int size) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Optional<StockMovement> appendIfAbsent(final StockMovement movement) {
      if (this.refuseNextAppend.getAndSet(false) || conflictsWithARow(movement)) {
        return Optional.empty();
      }
      final StockMovement stored = movement.toBuilder()
          .id("m-" + this.sequence.incrementAndGet()).version(0L).createdAt(STORED_AT).deleted(false).build();
      this.rows.add(stored);
      return Optional.of(stored);
    }

    private boolean conflictsWithARow(final StockMovement movement) {
      return this.rows.stream().anyMatch(row ->
          row.getIdempotencyKey().equals(movement.getIdempotencyKey())
              || (movement.getReversalOfMovementId() != null
              && movement.getReversalOfMovementId().equals(row.getReversalOfMovementId())));
    }
  }

  static final class InMemoryLevels implements StockLevelRepository {

    private final Map<String, Integer> onHand = new ConcurrentHashMap<>();
    private final AtomicInteger increases = new AtomicInteger();
    private final AtomicInteger decreaseAttempts = new AtomicInteger();

    void set(final String productId, final int quantity) {
      this.onHand.put(productId, quantity);
    }

    int increases() {
      return this.increases.get();
    }

    int decreaseAttempts() {
      return this.decreaseAttempts.get();
    }

    @Override
    public int availableQuantity(final String productId) {
      return this.onHand.getOrDefault(productId, 0);
    }

    @Override
    public void increase(final String productId, final int quantity) {
      this.increases.incrementAndGet();
      this.onHand.merge(productId, quantity, Integer::sum);
    }

    @Override
    public synchronized boolean decreaseIfAvailable(final String productId, final int quantity) {
      this.decreaseAttempts.incrementAndGet();
      final int current = this.onHand.getOrDefault(productId, 0);
      if (current < quantity) {
        return false;
      }
      this.onHand.put(productId, current - quantity);
      return true;
    }
  }

  static final class InMemoryProducts implements ProductRepository {

    private final Map<String, Product> products = new ConcurrentHashMap<>();

    void add(final String id) {
      this.products.put(id, Product.builder().id(id).name("Bolt").reference("REF-" + id).alertThreshold(1)
          .price(Money.of(BigDecimal.ONE)).deleted(false).build());
    }

    @Override
    public Product save(final Product product) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Optional<Product> findByIdAndDeletedFalse(final String id) {
      return Optional.ofNullable(this.products.get(id));
    }

    @Override
    public PageResult<Product> findAllByDeletedFalse(final int page, final int size) {
      throw new UnsupportedOperationException();
    }

    @Override
    public boolean existsByReferenceIgnoreCaseAndDeletedFalse(final String reference) {
      throw new UnsupportedOperationException();
    }
  }
}
