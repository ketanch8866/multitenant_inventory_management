package com.lirmo.multitenate.controlplane.tenant.infrastructure.provisioning;

import com.lirmo.multitenate.controlplane.tenant.domain.model.StepRecord;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantProvisioningQueue;
import com.lirmo.multitenate.shared.id.IdGenerator;
import com.lirmo.multitenate.shared.transaction.ControlPlaneTransactional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.Types;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

/**
 * Plain JDBC on the master database. Every change bumps the tenant's version, so the JPA side, which saves the whole
 * row, can never overwrite what the worker wrote with an older copy: it fails its version check instead.
 */
@Repository
public class JdbcTenantProvisioningQueue implements TenantProvisioningQueue {

  private static final String CLAIM_SQL = """
      UPDATE tenants
         SET provisioning_lease_owner = :owner, provisioning_lease_until = :until, version = version + 1
       WHERE id = (SELECT id FROM tenants
                    WHERE status = 'PROVISIONING' AND deleted = FALSE
                      AND (provisioning_lease_until IS NULL OR provisioning_lease_until < :now)
                    ORDER BY created_at, id
                    LIMIT 1
                    FOR UPDATE SKIP LOCKED)
      RETURNING id
      """;

  private static final String SAVE_SQL = """
      UPDATE tenants
         SET status = :status, provisioning_step = :step, provisioning_error = :error,
             provisioning_attempts = :attempts, last_provisioning_attempt_at = :lastAttemptAt,
             provisioning_lease_owner = :leaseOwner, provisioning_lease_until = :leaseUntil,
             admin_password = :adminPassword, activated_at = :activatedAt,
             updated_at = :updatedAt, version = version + 1
       WHERE id = :id AND version = :version AND status = 'PROVISIONING' AND provisioning_lease_owner = :owner
      """;

  private static final String RECORD_SQL = """
      INSERT INTO tenant_provisioning_steps (id, tenant_id, step, attempt, outcome, error, started_at, finished_at)
      VALUES (:id, :tenantId, :step, :attempt, :outcome, :error, :startedAt, :finishedAt)
      """;

  private final JdbcClient jdbc;
  private final IdGenerator ids;

  public JdbcTenantProvisioningQueue(
      @Qualifier("masterDataSource") final DataSource masterDataSource, final IdGenerator ids) {
    this.jdbc = JdbcClient.create(masterDataSource);
    this.ids = ids;
  }

  @Override
  @ControlPlaneTransactional
  public Optional<String> claimNext(final String owner, final Instant now, final Duration lease) {
    return this.jdbc.sql(CLAIM_SQL)
        .param("owner", owner)
        .param("until", at(now.plus(lease)))
        .param("now", at(now))
        .query(String.class)
        .optional();
  }

  @Override
  @ControlPlaneTransactional
  public boolean save(final String owner, final Tenant before, final Tenant after, final StepRecord record) {
    final int updated = this.jdbc.sql(SAVE_SQL)
        .param("status", after.getStatus().name())
        .param("step", after.getProvisioningStep() == null ? null : after.getProvisioningStep().name(), Types.VARCHAR)
        .param("error", after.getProvisioningError(), Types.VARCHAR)
        .param("attempts", after.getProvisioningAttempts())
        .param("lastAttemptAt", at(after.getLastProvisioningAttemptAt()), Types.TIMESTAMP_WITH_TIMEZONE)
        .param("leaseOwner", after.getProvisioningLeaseOwner(), Types.VARCHAR)
        .param("leaseUntil", at(after.getProvisioningLeaseUntil()), Types.TIMESTAMP_WITH_TIMEZONE)
        .param("adminPassword", after.getAdminPasswordHash(), Types.VARCHAR)
        .param("activatedAt", at(after.getActivatedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
        .param("updatedAt", at(after.getUpdatedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
        .param("id", before.getId())
        .param("version", before.getVersion())
        .param("owner", owner)
        .update();
    if (updated != 1) {
      return false;
    }
    this.jdbc.sql(RECORD_SQL)
        .param("id", this.ids.newId().toString())
        .param("tenantId", before.getId())
        .param("step", record.step().name())
        .param("attempt", record.attempt())
        .param("outcome", record.outcome().name())
        .param("error", record.error().isBlank() ? null : record.error(), Types.VARCHAR)
        .param("startedAt", at(record.startedAt()))
        .param("finishedAt", at(record.finishedAt()))
        .update();
    return true;
  }

  private static OffsetDateTime at(final Instant instant) {
    return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
  }
}
