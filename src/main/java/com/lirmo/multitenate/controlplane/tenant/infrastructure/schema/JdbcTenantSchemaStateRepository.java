package com.lirmo.multitenate.controlplane.tenant.infrastructure.schema;

import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaMigrationStatus;
import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaVersion;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantMigrationTarget;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantSchemaCandidate;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantSchemaStateRepository;
import com.lirmo.multitenate.shared.transaction.ControlPlaneTransactional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Plain JDBC on the master database. Every method is its own control-plane transaction: the master pool has
 * auto-commit off, so a write outside a transaction would never be committed.
 */
@Repository
@Slf4j
public class JdbcTenantSchemaStateRepository implements TenantSchemaStateRepository {

  private static final String CANDIDATES_SQL = """
      SELECT t.id AS tenant_id, t.db_name, s.host, s.port,
             st.schema_version, st.status, st.attempts, st.last_error, st.last_attempt_at,
             (c.tenant_id IS NOT NULL AND c.pending_password_cipher IS NULL) AS access_ready
        FROM tenants t
        JOIN shards s ON s.id = t.shard_id
        LEFT JOIN tenant_schema_state st ON st.tenant_id = t.id
        LEFT JOIN tenant_db_credentials c ON c.tenant_id = t.id
       WHERE t.status = 'ACTIVE' AND t.deleted = FALSE
       ORDER BY st.last_attempt_at NULLS FIRST, t.id
      """;

  private static final String VERSION_SQL = """
      SELECT schema_version
        FROM tenant_schema_state
       WHERE tenant_id = :tenantId AND schema_version IS NOT NULL
      """;

  private static final String MIGRATED_SQL = """
      INSERT INTO tenant_schema_state (tenant_id, schema_version, status, attempts, last_error, last_attempt_at, updated_at)
      VALUES (:tenantId, :version, 'MIGRATED', 0, NULL, :at, :at)
      ON CONFLICT (tenant_id) DO UPDATE
         SET schema_version = EXCLUDED.schema_version, status = 'MIGRATED', attempts = 0, last_error = NULL,
             last_attempt_at = EXCLUDED.last_attempt_at, updated_at = EXCLUDED.updated_at
      """;

  private static final String FAILED_SQL = """
      INSERT INTO tenant_schema_state (tenant_id, schema_version, status, attempts, last_error, last_attempt_at, updated_at)
      VALUES (:tenantId, NULL, 'FAILED', 1, :error, :at, :at)
      ON CONFLICT (tenant_id) DO UPDATE
         SET status = 'FAILED', attempts = tenant_schema_state.attempts + 1, last_error = EXCLUDED.last_error,
             last_attempt_at = EXCLUDED.last_attempt_at, updated_at = EXCLUDED.updated_at
      """;

  private final JdbcClient jdbc;

  public JdbcTenantSchemaStateRepository(@Qualifier("masterDataSource") final DataSource masterDataSource) {
    this.jdbc = JdbcClient.create(masterDataSource);
  }

  private static TenantSchemaCandidate toCandidate(final String tenantId, final ResultSet row) throws SQLException {
    final String version = row.getString("schema_version");
    final String status = row.getString("status");
    final OffsetDateTime lastAttempt = row.getObject("last_attempt_at", OffsetDateTime.class);
    return new TenantSchemaCandidate(
        tenantId,
        new TenantMigrationTarget(row.getString("host"), row.getInt("port"), row.getString("db_name")),
        version == null ? null : SchemaVersion.of(version),
        status == null ? SchemaMigrationStatus.NOT_STARTED : SchemaMigrationStatus.valueOf(status),
        row.getInt("attempts"),
        row.getString("last_error"),
        lastAttempt == null ? null : lastAttempt.toInstant(),
        row.getBoolean("access_ready"));
  }

  @Override
  @ControlPlaneTransactional(readOnly = true)
  public List<TenantSchemaCandidate> findActiveCandidates() {
    return this.jdbc.sql(CANDIDATES_SQL)
        .query(this::mapCandidate)
        .list()
        .stream()
        .filter(Objects::nonNull)
        .toList();
  }

  @Override
  @ControlPlaneTransactional(readOnly = true)
  public Optional<SchemaVersion> findVersion(final String tenantId) {
    return this.jdbc.sql(VERSION_SQL)
        .param("tenantId", tenantId)
        .query(String.class)
        .optional()
        .map(SchemaVersion::of);
  }

  @Override
  @ControlPlaneTransactional
  public void recordMigrated(final String tenantId, final SchemaVersion version, final Instant at) {
    this.jdbc.sql(MIGRATED_SQL)
        .param("tenantId", tenantId)
        .param("version", version.toString())
        .param("at", OffsetDateTime.ofInstant(at, ZoneOffset.UTC))
        .update();
  }

  @Override
  @ControlPlaneTransactional
  public void recordFailed(final String tenantId, final String error, final Instant at) {
    this.jdbc.sql(FAILED_SQL)
        .param("tenantId", tenantId)
        .param("error", error)
        .param("at", OffsetDateTime.ofInstant(at, ZoneOffset.UTC))
        .update();
  }

  /**
   * One unusable row (a mistyped shard host, say) must not stop every other tenant from being migrated.
   */
  private TenantSchemaCandidate mapCandidate(final ResultSet row, final int rowNumber) throws SQLException {
    final String tenantId = row.getString("tenant_id");
    try {
      return toCandidate(tenantId, row);
    } catch (final IllegalArgumentException e) {
      log.error("Tenant skipped by the schema migrator because its row is unusable - tenantId: {}", tenantId, e);
      return null;
    }
  }
}
