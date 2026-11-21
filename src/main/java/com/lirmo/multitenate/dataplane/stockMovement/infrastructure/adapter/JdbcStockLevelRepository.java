package com.lirmo.multitenate.dataplane.stockMovement.infrastructure.adapter;

import com.lirmo.multitenate.dataplane.stockMovement.domain.port.out.StockLevelRepository;
import com.lirmo.multitenate.shared.transaction.TenantTransactional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.time.Clock;
import java.time.OffsetDateTime;

/**
 * Plain JDBC on the tenant database, in the caller's tenant transaction (the connection is the one JPA already holds).
 * Each change is a single statement, so concurrent movements queue on the row lock instead of racing.
 */
@Repository
public class JdbcStockLevelRepository implements StockLevelRepository {

  private static final String AVAILABLE_SQL = "SELECT on_hand FROM stock_levels WHERE product_id = :productId";

  private static final String INCREASE_SQL = """
      INSERT INTO stock_levels (product_id, on_hand, updated_at)
      VALUES (:productId, :quantity, :now)
      ON CONFLICT (product_id) DO UPDATE
         SET on_hand = stock_levels.on_hand + EXCLUDED.on_hand, updated_at = EXCLUDED.updated_at
      """;

  private static final String DECREASE_SQL = """
      UPDATE stock_levels
         SET on_hand = on_hand - :quantity, updated_at = :now
       WHERE product_id = :productId AND on_hand >= :quantity
      """;

  private final JdbcClient jdbc;
  private final Clock clock;

  public JdbcStockLevelRepository(
      @Qualifier("tenantRoutingDataSource") final DataSource tenantDataSource, final Clock clock) {
    this.jdbc = JdbcClient.create(tenantDataSource);
    this.clock = clock;
  }

  @Override
  @TenantTransactional(readOnly = true)
  public int availableQuantity(final String productId) {
    return this.jdbc.sql(AVAILABLE_SQL)
        .param("productId", productId)
        .query(Integer.class)
        .optional()
        .orElse(0);
  }

  @Override
  @TenantTransactional
  public void increase(final String productId, final int quantity) {
    this.jdbc.sql(INCREASE_SQL)
        .param("productId", productId)
        .param("quantity", quantity)
        .param("now", now())
        .update();
  }

  @Override
  @TenantTransactional
  public boolean decreaseIfAvailable(final String productId, final int quantity) {
    return this.jdbc.sql(DECREASE_SQL)
        .param("productId", productId)
        .param("quantity", quantity)
        .param("now", now())
        .update() == 1;
  }

  private OffsetDateTime now() {
    return OffsetDateTime.ofInstant(this.clock.instant(), java.time.ZoneOffset.UTC);
  }
}
