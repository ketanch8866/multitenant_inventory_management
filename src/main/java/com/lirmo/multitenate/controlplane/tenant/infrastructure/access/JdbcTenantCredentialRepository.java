package com.lirmo.multitenate.controlplane.tenant.infrastructure.access;

import com.lirmo.multitenate.controlplane.tenant.domain.model.StoredCredentials;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantCredentialRepository;
import com.lirmo.multitenate.shared.crypto.SecretCipher;
import com.lirmo.multitenate.shared.transaction.ControlPlaneTransactional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

/**
 * Plain JDBC on the master database; each method is its own control-plane transaction (the master pool has auto-commit off).
 */
@Repository
public class JdbcTenantCredentialRepository implements TenantCredentialRepository {

  private static final String FIND_SQL = """
      SELECT db_user, password_cipher, key_id, created_at, rotated_at
        FROM tenant_db_credentials
       WHERE tenant_id = :tenantId
      """;

  private static final String SAVE_SQL = """
      INSERT INTO tenant_db_credentials (tenant_id, db_user, password_cipher, key_id, created_at, rotated_at)
      VALUES (:tenantId, :user, :cipher, :keyId, :at, NULL)
      ON CONFLICT (tenant_id) DO UPDATE
         SET db_user = EXCLUDED.db_user, password_cipher = EXCLUDED.password_cipher, key_id = EXCLUDED.key_id,
             rotated_at = EXCLUDED.created_at
      """;

  private static final String FIND_PENDING_SQL = """
      SELECT pending_key_id, pending_password_cipher
        FROM tenant_db_credentials
       WHERE tenant_id = :tenantId AND pending_password_cipher IS NOT NULL
      """;

  private static final String SAVE_PENDING_SQL = """
      UPDATE tenant_db_credentials
         SET pending_password_cipher = :cipher, pending_key_id = :keyId
       WHERE tenant_id = :tenantId
      """;

  private static final String PROMOTE_SQL = """
      UPDATE tenant_db_credentials
         SET password_cipher = pending_password_cipher, key_id = pending_key_id,
             pending_password_cipher = NULL, pending_key_id = NULL, rotated_at = :at
       WHERE tenant_id = :tenantId AND pending_password_cipher IS NOT NULL
      """;

  private static final String DUE_SQL = """
      SELECT c.tenant_id
        FROM tenant_db_credentials c
        JOIN tenants t ON t.id = c.tenant_id AND t.status = 'ACTIVE' AND t.deleted = FALSE
       WHERE COALESCE(c.rotated_at, c.created_at) < :cutoff AND c.pending_password_cipher IS NULL
       ORDER BY COALESCE(c.rotated_at, c.created_at), c.tenant_id
       LIMIT :limit
      """;

  private final JdbcClient jdbc;

  public JdbcTenantCredentialRepository(@Qualifier("masterDataSource") final DataSource masterDataSource) {
    this.jdbc = JdbcClient.create(masterDataSource);
  }

  @Override
  @ControlPlaneTransactional(readOnly = true)
  public Optional<StoredCredentials> find(final String tenantId) {
    return this.jdbc.sql(FIND_SQL)
        .param("tenantId", tenantId)
        .query((row, rowNumber) -> {
          final OffsetDateTime rotated = row.getObject("rotated_at", OffsetDateTime.class);
          return new StoredCredentials(
              row.getString("db_user"),
              new SecretCipher.Encrypted(row.getString("key_id"), row.getBytes("password_cipher")),
              row.getObject("created_at", OffsetDateTime.class).toInstant(),
              rotated == null ? null : rotated.toInstant());
        })
        .optional();
  }

  @Override
  @ControlPlaneTransactional
  public void save(final String tenantId, final String user, final SecretCipher.Encrypted password, final Instant at) {
    this.jdbc.sql(SAVE_SQL)
        .param("tenantId", tenantId)
        .param("user", user)
        .param("cipher", password.bytes())
        .param("keyId", password.keyId())
        .param("at", OffsetDateTime.ofInstant(at, ZoneOffset.UTC))
        .update();
  }

  @Override
  @ControlPlaneTransactional(readOnly = true)
  public Optional<SecretCipher.Encrypted> findPending(final String tenantId) {
    return this.jdbc.sql(FIND_PENDING_SQL)
        .param("tenantId", tenantId)
        .query((row, rowNumber) ->
            new SecretCipher.Encrypted(row.getString("pending_key_id"), row.getBytes("pending_password_cipher")))
        .optional();
  }

  @Override
  @ControlPlaneTransactional
  public void savePending(final String tenantId, final SecretCipher.Encrypted password) {
    final int updated = this.jdbc.sql(SAVE_PENDING_SQL)
        .param("tenantId", tenantId)
        .param("cipher", password.bytes())
        .param("keyId", password.keyId())
        .update();
    if (updated != 1) {
      throw new IllegalStateException("A rotation needs stored credentials, and tenant " + tenantId + " has none");
    }
  }

  @Override
  @ControlPlaneTransactional
  public void promotePending(final String tenantId, final Instant at) {
    this.jdbc.sql(PROMOTE_SQL)
        .param("tenantId", tenantId)
        .param("at", OffsetDateTime.ofInstant(at, ZoneOffset.UTC))
        .update();
  }

  @Override
  @ControlPlaneTransactional(readOnly = true)
  public List<String> findTenantIdsDueForRotation(final Instant cutoff, final int limit) {
    return this.jdbc.sql(DUE_SQL)
        .param("cutoff", OffsetDateTime.ofInstant(cutoff, ZoneOffset.UTC))
        .param("limit", limit)
        .query(String.class)
        .list();
  }
}
