package com.lirmo.multitenate.dataplane.stockMovement.infrastructure.adapter;

import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.out.StockMovementAppender;
import com.lirmo.multitenate.shared.id.IdGenerator;
import com.lirmo.multitenate.shared.tenancy.CurrentTenantId;
import com.lirmo.multitenate.shared.transaction.TenantTransactional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

/**
 * {@code ON CONFLICT DO NOTHING} covers every unique constraint of the ledger, so a repeated idempotency key and a
 * second reversal of the same movement are both answered with "not added" instead of an error that would poison the
 * transaction. The tenant id is written explicitly because this bypasses Hibernate, which normally fills it in.
 */
@Repository
public class JdbcStockMovementAppender implements StockMovementAppender {

  private static final String INSERT_SQL = """
      INSERT INTO stock_movements (id, tenant_id, type_mvt, quantity, date_mvt, comment, product_id, idempotency_key,
                                   reversal_of_movement_id, version, created_at, created_by, deleted)
      VALUES (:id, :tenantId, :type, :quantity, :date, :comment, :productId, :idempotencyKey,
              :reversalOf, 0, :createdAt, :createdBy, FALSE)
      ON CONFLICT DO NOTHING
      """;

  private final JdbcClient jdbc;
  private final IdGenerator ids;
  private final Clock clock;
  private final CurrentTenantId currentTenant;

  public JdbcStockMovementAppender(
      @Qualifier("tenantRoutingDataSource") final DataSource tenantDataSource,
      final IdGenerator ids,
      final Clock clock,
      final CurrentTenantId currentTenant) {
    this.jdbc = JdbcClient.create(tenantDataSource);
    this.ids = ids;
    this.clock = clock;
    this.currentTenant = currentTenant;
  }

  @Override
  @TenantTransactional
  public Optional<StockMovement> appendIfAbsent(final StockMovement movement) {
    final String id = this.ids.newId().toString();
    final Instant createdAt = movement.getCreatedAt() != null ? movement.getCreatedAt() : this.clock.instant();
    final int added = this.jdbc.sql(INSERT_SQL)
        .param("id", id)
        .param("tenantId", this.currentTenant.require())
        .param("type", movement.getTypeMvt().name())
        .param("quantity", movement.getQuantity())
        .param("date", movement.getDateMvt())
        .param("comment", movement.getComment(), Types.VARCHAR)
        .param("productId", movement.getProductId())
        .param("idempotencyKey", movement.getIdempotencyKey())
        .param("reversalOf", movement.getReversalOfMovementId(), Types.VARCHAR)
        .param("createdAt", OffsetDateTime.ofInstant(createdAt, ZoneOffset.UTC))
        .param("createdBy", movement.getCreatedBy())
        .update();
    if (added == 0) {
      return Optional.empty();
    }
    return Optional.of(movement.toBuilder().id(id).version(0L).createdAt(createdAt).deleted(false).build());
  }
}
