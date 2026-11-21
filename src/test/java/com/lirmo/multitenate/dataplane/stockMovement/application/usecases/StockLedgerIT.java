package com.lirmo.multitenate.dataplane.stockMovement.application.usecases;

import com.lirmo.multitenate.dataplane.product.application.usecases.support.ProductLookupHelper;
import com.lirmo.multitenate.dataplane.product.domain.model.Money;
import com.lirmo.multitenate.dataplane.product.domain.model.Product;
import com.lirmo.multitenate.dataplane.product.domain.port.out.ProductRepository;
import com.lirmo.multitenate.dataplane.stockMovement.application.usecases.support.StockLevelUpdater;
import com.lirmo.multitenate.dataplane.stockMovement.domain.exception.StockDomainException;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovementType;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.command.CreateStockMovementCommand;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.command.ReverseStockMovementCommand;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.out.StockMovementRepository;
import com.lirmo.multitenate.dataplane.stockMovement.infrastructure.adapter.JdbcStockLevelRepository;
import com.lirmo.multitenate.dataplane.stockMovement.infrastructure.adapter.JdbcStockMovementAppender;
import com.lirmo.multitenate.shared.id.UuidV7Generator;
import com.lirmo.multitenate.shared.models.PageResult;
import com.lirmo.multitenate.shared.tenancy.CurrentTenantId;
import com.lirmo.multitenate.testsupport.PostgresTestSupport;
import com.lirmo.multitenate.testsupport.TenantFixtures;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The real services and the real JDBC adapters on a real tenant database (V1 and V2 applied by Flyway), with a pool
 * smaller than the number of concurrent requests, as in production. Each service call runs in its own transaction, the
 * way {@code @TenantTransactional} runs it. Only the read side (a few SELECTs the JPA adapters normally do) is replaced
 * by plain JDBC here.
 */
class StockLedgerIT {

  private static final String TENANT = "it-tenant";

  private final HikariDataSource pool;
  private final JdbcClient jdbc;
  private final TransactionTemplate transaction;
  private final CreateStockMovementService create;
  private final ReverseStockMovementService reverse;
  private final GetAvailableQuantityService available;
  private final String productId;

  StockLedgerIT() {
    final String database = PostgresTestSupport.createDatabase("tenant");
    Flyway.configure()
        .dataSource(PostgresTestSupport.urlOf(database), PostgresTestSupport.adminUsername(), PostgresTestSupport.adminPassword())
        .locations("classpath:db/migration/tenant")
        .load()
        .migrate();
    final HikariConfig config = new HikariConfig();
    config.setJdbcUrl(PostgresTestSupport.urlOf(database));
    config.setUsername(PostgresTestSupport.adminUsername());
    config.setPassword(PostgresTestSupport.adminPassword());
    config.setMaximumPoolSize(20);
    this.pool = new HikariDataSource(config);
    this.jdbc = JdbcClient.create(this.pool);
    this.transaction = new TransactionTemplate(new DataSourceTransactionManager(this.pool));

    final Clock clock = Clock.systemUTC();
    final CurrentTenantId tenant = () -> TENANT;
    final JdbcStockLevelRepository levels = new JdbcStockLevelRepository(this.pool, clock);
    final JdbcStockMovementAppender appender =
        new JdbcStockMovementAppender(this.pool, new UuidV7Generator(clock), clock, tenant);
    final StockLevelUpdater updater = new StockLevelUpdater(levels);
    final StockMovementRepository reads = new JdbcLedgerReads(this.jdbc);
    final ProductLookupHelper products = new ProductLookupHelper(new JdbcProducts(this.jdbc));
    this.create = new CreateStockMovementService(reads, appender, updater, products);
    this.reverse = new ReverseStockMovementService(reads, appender, updater, products);
    this.available = new GetAvailableQuantityService(levels);
    this.productId = TenantFixtures.insertProduct(this.pool, TENANT);
  }

  @AfterEach
  void closePool() {
    this.pool.close();
  }

  @Test
  void twoHundredParallelOutMovementsNeverTakeMoreThanIsOnHand() throws Exception {
    final StockMovement seeded = stock(100);

    final List<Outcome> outcomes = inParallel(200, n -> outCommand(1, "out-" + n));

    assertEquals(100, succeeded(outcomes));
    assertEquals(100, rejected(outcomes));
    assertTrue(outcomes.stream().filter(o -> !o.succeeded()).allMatch(o -> o.failure() instanceof StockDomainException));
    assertEquals(0, level());
    assertEquals(100, ledgerRows("OUT"), "a rejected movement must leave no row behind");
    assertEquals(1, ledgerRows("IN"));
    assertLedgerAgreesWithLevel();
    assertTrue(seeded.getId() != null);
  }

  @Test
  void parallelOutMovementsOfThreeFromOneHundredAcceptExactlyThirtyThree() throws Exception {
    stock(100);

    final List<Outcome> outcomes = inParallel(100, n -> outCommand(3, "out-" + n));

    assertEquals(33, succeeded(outcomes));
    assertEquals(67, rejected(outcomes));
    assertEquals(1, level());
    assertLedgerAgreesWithLevel();
  }

  @Test
  void parallelInAndOutMovementsLeaveTheLevelEqualToTheLedger() throws Exception {
    final List<Outcome> outcomes = inParallel(200, n -> n % 2 == 0 ? inCommand(2, "in-" + n) : outCommand(1, "out-" + n));

    final long acceptedOut = outcomes.stream().filter(o -> o.succeeded() && o.movement().getTypeMvt() == StockMovementType.OUT).count();
    assertEquals(200 - acceptedOut, level(), "100 INs of 2 minus the accepted OUTs of 1");
    assertTrue(level() >= 0);
    assertLedgerAgreesWithLevel();
  }

  @Test
  void fiftyParallelRequestsWithOneIdempotencyKeyCreateExactlyOneMovement() throws Exception {
    final List<Outcome> outcomes = inParallel(50, n -> inCommand(5, "the-same-key"));

    assertEquals(50, succeeded(outcomes), "every retry must be answered, not rejected");
    assertEquals(1, outcomes.stream().map(o -> o.movement().getId()).distinct().count(), "all retries get the same movement");
    assertEquals(1, ledgerRows("IN"));
    assertEquals(5, level());
    assertLedgerAgreesWithLevel();
  }

  @Test
  void aRejectedMovementLeavesNoTraceInTheLedger() {
    stock(5);

    assertThrows(StockDomainException.class, () -> inTransaction(() -> this.create.createStockMovement(outCommand(10, "too-much"))));

    assertEquals(0, ledgerRows("OUT"));
    assertEquals(5, level());
    assertLedgerAgreesWithLevel();
  }

  @Test
  void thirtyParallelReversalsOfOneMovementSucceedExactlyOnce() throws Exception {
    final StockMovement seeded = stock(10);
    final CountDownLatch go = new CountDownLatch(1);
    final List<Outcome> outcomes = new ArrayList<>();

    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      final List<Future<Outcome>> futures = new ArrayList<>();
      for (int i = 0; i < 30; i++) {
        final String key = "reverse-" + i;
        futures.add(executor.submit(() -> {
          go.await();
          return attempt(() -> this.reverse.reverseStockMovement(
              new ReverseStockMovementCommand(seeded.getId(), "entered twice", key, "admin")));
        }));
      }
      go.countDown();
      for (final Future<Outcome> future : futures) {
        outcomes.add(future.get(2, TimeUnit.MINUTES));
      }
    }

    assertEquals(1, succeeded(outcomes));
    assertEquals(29, rejected(outcomes));
    assertTrue(outcomes.stream().filter(o -> !o.succeeded())
        .allMatch(o -> o.failure() instanceof StockDomainException && o.failure().getMessage().contains("already been reversed")));
    assertEquals(0, level());
    assertEquals(1, ledgerRows("OUT"));
    assertLedgerAgreesWithLevel();
  }

  @Test
  void theLevelCanNeverBeWrittenBelowZeroNotEvenByHand() {
    stock(5);

    assertThrows(DataIntegrityViolationException.class, () -> this.jdbc
        .sql("UPDATE stock_levels SET on_hand = -1 WHERE product_id = :productId")
        .param("productId", this.productId)
        .update());
  }

  @Test
  void theAvailableQuantityIsTheLevelAndZeroForAProductThatNeverHadStock() {
    assertEquals(0, availableFor(this.productId));

    stock(5);

    assertEquals(5, availableFor(this.productId));
    assertEquals(0, availableFor("a-product-without-stock"));
  }

  private int availableFor(final String product) {
    return inTransaction(() -> this.available.getAvailableQuantity(product));
  }

  private StockMovement stock(final int quantity) {
    return inTransaction(() -> this.create.createStockMovement(inCommand(quantity, "seed-" + System.nanoTime())));
  }

  private CreateStockMovementCommand inCommand(final int quantity, final String key) {
    return command(StockMovementType.IN, quantity, key);
  }

  private CreateStockMovementCommand outCommand(final int quantity, final String key) {
    return command(StockMovementType.OUT, quantity, key);
  }

  private CreateStockMovementCommand command(final StockMovementType type, final int quantity, final String key) {
    return new CreateStockMovementCommand(this.productId, type, quantity, LocalDate.now(), "it", key, "it-user");
  }

  private <T> T inTransaction(final Supplier<T> work) {
    return this.transaction.execute(status -> work.get());
  }

  private Outcome attempt(final Supplier<StockMovement> work) {
    try {
      return new Outcome(inTransaction(work), null);
    } catch (final RuntimeException e) {
      return new Outcome(null, e);
    }
  }

  private List<Outcome> inParallel(final int count, final IntFunction<CreateStockMovementCommand> commands) throws Exception {
    final CountDownLatch go = new CountDownLatch(1);
    final List<Outcome> outcomes = new ArrayList<>();
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      final List<Future<Outcome>> futures = new ArrayList<>();
      for (int i = 0; i < count; i++) {
        final CreateStockMovementCommand command = commands.apply(i);
        futures.add(executor.submit(() -> {
          go.await();
          return attempt(() -> this.create.createStockMovement(command));
        }));
      }
      go.countDown();
      for (final Future<Outcome> future : futures) {
        outcomes.add(future.get(2, TimeUnit.MINUTES));
      }
    }
    return outcomes;
  }

  private static long succeeded(final List<Outcome> outcomes) {
    return outcomes.stream().filter(Outcome::succeeded).count();
  }

  private static long rejected(final List<Outcome> outcomes) {
    return outcomes.stream().filter(o -> !o.succeeded()).count();
  }

  private int level() {
    return this.jdbc.sql("SELECT COALESCE((SELECT on_hand FROM stock_levels WHERE product_id = :p), 0)")
        .param("p", this.productId).query(Integer.class).single();
  }

  private int ledgerRows(final String type) {
    return this.jdbc.sql("SELECT count(*) FROM stock_movements WHERE product_id = :p AND type_mvt = :t")
        .param("p", this.productId).param("t", type).query(Integer.class).single();
  }

  /** What the old code computed on every call must still be what the level says. */
  private void assertLedgerAgreesWithLevel() {
    final int ledger = this.jdbc.sql("""
        SELECT COALESCE(SUM(CASE WHEN type_mvt = 'IN' THEN quantity ELSE -quantity END), 0)
          FROM stock_movements WHERE product_id = :p AND deleted = FALSE
        """).param("p", this.productId).query(Integer.class).single();
    assertEquals(ledger, level(), "stock_levels disagrees with the ledger");
    assertTrue(ledger >= 0, "the ledger adds up to less than zero");
  }

  private record Outcome(StockMovement movement, RuntimeException failure) {
    boolean succeeded() {
      return this.failure == null;
    }
  }

  private static final class JdbcLedgerReads implements StockMovementRepository {

    private static final String COLUMNS = "id, type_mvt, quantity, date_mvt, comment, product_id, idempotency_key, "
        + "reversal_of_movement_id, version, created_at, created_by, deleted";

    private final JdbcClient jdbc;

    JdbcLedgerReads(final JdbcClient jdbc) {
      this.jdbc = jdbc;
    }

    @Override
    public Optional<StockMovement> findByIdempotencyKey(final String idempotencyKey) {
      return this.jdbc.sql("SELECT " + COLUMNS + " FROM stock_movements WHERE idempotency_key = :key")
          .param("key", idempotencyKey).query(JdbcLedgerReads::map).optional();
    }

    @Override
    public Optional<StockMovement> findByIdAndDeletedFalse(final String id) {
      return this.jdbc.sql("SELECT " + COLUMNS + " FROM stock_movements WHERE id = :id AND deleted = FALSE")
          .param("id", id).query(JdbcLedgerReads::map).optional();
    }

    @Override
    public boolean existsByReversalOfMovementId(final String movementId) {
      return this.jdbc.sql("SELECT count(*) FROM stock_movements WHERE reversal_of_movement_id = :id")
          .param("id", movementId).query(Integer.class).single() > 0;
    }

    @Override
    public PageResult<StockMovement> findAllByProductIdAndDeletedFalse(final String productId, final int page, final int size) {
      throw new UnsupportedOperationException();
    }

    private static StockMovement map(final ResultSet row, final int rowNumber) throws SQLException {
      return StockMovement.builder()
          .id(row.getString("id"))
          .typeMvt(StockMovementType.valueOf(row.getString("type_mvt")))
          .quantity(row.getInt("quantity"))
          .dateMvt(row.getObject("date_mvt", LocalDate.class))
          .comment(row.getString("comment"))
          .productId(row.getString("product_id"))
          .idempotencyKey(row.getString("idempotency_key"))
          .reversalOfMovementId(row.getString("reversal_of_movement_id"))
          .version(row.getLong("version"))
          .createdAt(row.getObject("created_at", OffsetDateTime.class).toInstant())
          .createdBy(row.getString("created_by"))
          .deleted(row.getBoolean("deleted"))
          .build();
    }
  }

  private static final class JdbcProducts implements ProductRepository {

    private final JdbcClient jdbc;

    JdbcProducts(final JdbcClient jdbc) {
      this.jdbc = jdbc;
    }

    @Override
    public Optional<Product> findByIdAndDeletedFalse(final String id) {
      return this.jdbc.sql("SELECT id, name, reference, alert_threshold, price FROM products WHERE id = :id AND deleted = FALSE")
          .param("id", id)
          .query((row, rowNumber) -> Product.builder()
              .id(row.getString("id"))
              .name(row.getString("name"))
              .reference(row.getString("reference"))
              .alertThreshold(row.getInt("alert_threshold"))
              .price(Money.of(row.getBigDecimal("price")))
              .deleted(false)
              .build())
          .optional();
    }

    @Override
    public Product save(final Product product) {
      throw new UnsupportedOperationException();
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
