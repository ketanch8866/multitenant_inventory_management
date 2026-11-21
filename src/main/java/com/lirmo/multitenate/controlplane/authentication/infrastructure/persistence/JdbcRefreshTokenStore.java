package com.lirmo.multitenate.controlplane.authentication.infrastructure.persistence;

import com.lirmo.multitenate.controlplane.authentication.domain.models.ClientContext;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshPrincipal;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRecord;
import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;
import com.lirmo.multitenate.controlplane.authentication.domain.port.out.RefreshTokenStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

/**
 * Plain SQL on the master database rather than a JPA entity: rotation needs one atomic
 * {@code UPDATE ... RETURNING}, which JPA cannot express. It joins the surrounding master transaction because it
 * uses the same DataSource.
 */
@Repository
public class JdbcRefreshTokenStore implements RefreshTokenStore {

  private static final String TENANT_USER = "TENANT_USER";
  private static final String PLATFORM_USER = "PLATFORM_USER";

  private static final String COLUMNS = "id, family_id, token_hash, principal_type, principal_id, tenant_id, "
      + "issued_at, expires_at, rotated_at, revoked_at, ip, user_agent";

  private static final String INSERT = """
      INSERT INTO refresh_tokens
        (id, family_id, token_hash, principal_type, principal_id, tenant_id, issued_at, expires_at, ip, user_agent)
      VALUES
        (:id, :familyId, :tokenHash, :principalType, :principalId, :tenantId, :issuedAt, :expiresAt, :ip, :userAgent)
      """;

  private static final String CONSUME_ACTIVE = """
      UPDATE refresh_tokens
         SET rotated_at = :now
       WHERE token_hash = :tokenHash
         AND principal_type = :principalType
         AND rotated_at IS NULL
         AND revoked_at IS NULL
         AND expires_at > :now
      RETURNING %s
      """.formatted(COLUMNS);

  private static final String FIND_BY_HASH = """
      SELECT %s
        FROM refresh_tokens
       WHERE token_hash = :tokenHash
      """.formatted(COLUMNS);

  private static final String REVOKE_FAMILY = """
      UPDATE refresh_tokens
         SET revoked_at = :now
       WHERE family_id = :familyId
         AND revoked_at IS NULL
      """;

  private static final String REVOKE_PRINCIPAL = """
      UPDATE refresh_tokens
         SET revoked_at = :now
       WHERE principal_type = :principalType
         AND principal_id = :principalId
         AND revoked_at IS NULL
      """;

  private static final String REVOKE_TENANT = """
      UPDATE refresh_tokens
         SET revoked_at = :now
       WHERE tenant_id = :tenantId
         AND revoked_at IS NULL
      """;

  private static final RowMapper<RefreshTokenRecord> ROW_MAPPER = JdbcRefreshTokenStore::mapRow;

  private final JdbcClient jdbc;

  public JdbcRefreshTokenStore(@Qualifier("masterDataSource") final DataSource masterDataSource) {
    this.jdbc = JdbcClient.create(masterDataSource);
  }

  private static RefreshTokenRecord mapRow(final ResultSet rs, final int rowNumber) throws SQLException {
    return new RefreshTokenRecord(
        rs.getObject("id", UUID.class),
        rs.getObject("family_id", UUID.class),
        rs.getString("token_hash"),
        principalOf(rs),
        instantOf(rs, "issued_at"),
        instantOf(rs, "expires_at"),
        instantOf(rs, "rotated_at"),
        instantOf(rs, "revoked_at"),
        new ClientContext(rs.getString("ip"), rs.getString("user_agent")));
  }

  private static RefreshPrincipal principalOf(final ResultSet rs) throws SQLException {
    final String id = rs.getString("principal_id");
    return switch (rs.getString("principal_type")) {
      case TENANT_USER ->
          new RefreshPrincipal.OfTenantUser(id, rs.getString("tenant_id"));
      case PLATFORM_USER -> new RefreshPrincipal.OfPlatformUser(id);
      default ->
          throw new IllegalStateException("Unknown principal_type in refresh_tokens");
    };
  }

  private static String tenantIdOf(final RefreshPrincipal principal) {
    return principal instanceof RefreshPrincipal.OfTenantUser tenantUser ? tenantUser.tenantId() : null;
  }

  private static OffsetDateTime utc(final Instant instant) {
    return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
  }

  private static Instant instantOf(final ResultSet rs, final String column) throws SQLException {
    final OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
    return value == null ? null : value.toInstant();
  }

  @Override
  public void insert(final RefreshTokenRecord token) {
    this.jdbc.sql(INSERT)
        .param("id", token.id())
        .param("familyId", token.familyId())
        .param("tokenHash", token.tokenHash())
        .param("principalType", token.principal().type().name())
        .param("principalId", token.principal().id())
        .param("tenantId", tenantIdOf(token.principal()), Types.VARCHAR)
        .param("issuedAt", utc(token.issuedAt()))
        .param("expiresAt", utc(token.expiresAt()))
        .param("ip", token.client().ip())
        .param("userAgent", token.client().userAgent())
        .update();
  }

  @Override
  public Optional<RefreshTokenRecord> consumeActive(final String tokenHash,
                                                    final TokenClaims.PrincipalType principalType,
                                                    final Instant now) {
    return this.jdbc.sql(CONSUME_ACTIVE)
        .param("tokenHash", tokenHash)
        .param("principalType", principalType.name())
        .param("now", utc(now))
        .query(ROW_MAPPER)
        .optional();
  }

  @Override
  public Optional<RefreshTokenRecord> findByHash(final String tokenHash) {
    return this.jdbc.sql(FIND_BY_HASH)
        .param("tokenHash", tokenHash)
        .query(ROW_MAPPER)
        .optional();
  }

  @Override
  public int revokeFamily(final UUID familyId, final Instant now) {
    return this.jdbc.sql(REVOKE_FAMILY)
        .param("familyId", familyId)
        .param("now", utc(now))
        .update();
  }

  @Override
  public int revokeAllOf(final TokenClaims.PrincipalType principalType, final String principalId, final Instant now) {
    return this.jdbc.sql(REVOKE_PRINCIPAL)
        .param("principalType", principalType.name())
        .param("principalId", principalId)
        .param("now", utc(now))
        .update();
  }

  @Override
  public int revokeAllOfTenant(final String tenantId, final Instant now) {
    return this.jdbc.sql(REVOKE_TENANT)
        .param("tenantId", tenantId)
        .param("now", utc(now))
        .update();
  }
}
