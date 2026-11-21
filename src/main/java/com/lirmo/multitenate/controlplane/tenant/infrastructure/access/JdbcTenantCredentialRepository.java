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
import java.util.Optional;

/** Plain JDBC on the master database; each method is its own control-plane transaction (the master pool has auto-commit off). */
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
}
