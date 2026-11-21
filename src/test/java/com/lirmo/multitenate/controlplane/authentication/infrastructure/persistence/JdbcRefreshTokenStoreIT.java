package com.lirmo.multitenate.controlplane.authentication.infrastructure.persistence;

import com.lirmo.multitenate.controlplane.authentication.domain.models.ClientContext;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshPrincipal;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRecord;
import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;
import com.lirmo.multitenate.testsupport.PostgresTestSupport;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.sql.Types;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The SQL that makes rotation safe, run against a real PostgreSQL 18 with the real V4 migration.
 */
class JdbcRefreshTokenStoreIT {

  private static final Instant NOW = Instant.parse("2026-10-24T10:00:00Z");
  private static final TokenClaims.PrincipalType TENANT_USER = TokenClaims.PrincipalType.TENANT_USER;

  private static JdbcRefreshTokenStore store;
  private static JdbcClient jdbc;

  @BeforeAll
  static void migrateAndWire() {
    final DataSource database = PostgresTestSupport.newDatabase("tokens");
    Flyway.configure().dataSource(database).locations("classpath:db/migration/master").load().migrate();
    store = new JdbcRefreshTokenStore(database);
    jdbc = JdbcClient.create(database);
  }

  private static RefreshTokenRecord tenantToken(final String hash, final UUID familyId, final Instant expiresAt) {
    return RefreshTokenRecord.issued(
        UUID.randomUUID(), familyId, hash, new RefreshPrincipal.OfTenantUser("user-1", "tenant-1"),
        NOW, expiresAt, new ClientContext("203.0.113.7", "JUnit"));
  }

  private static RefreshTokenRecord tokenFor(final RefreshPrincipal principal) {
    return RefreshTokenRecord.issued(UUID.randomUUID(), UUID.randomUUID(), randomHash(), principal,
        NOW, NOW.plus(Duration.ofDays(30)), new ClientContext("203.0.113.7", "JUnit"));
  }

  private static String randomHash() {
    return (UUID.randomUUID() + "" + UUID.randomUUID()).replace("-", "");
  }

  private static void insertRaw(final String hash, final String principalType, final String tenantId) {
    jdbc.sql("""
            INSERT INTO refresh_tokens
              (id, family_id, token_hash, principal_type, principal_id, tenant_id, issued_at, expires_at, ip, user_agent)
            VALUES
              (:id, :familyId, :hash, :type, 'user-1', :tenantId, :issuedAt, :expiresAt, '', '')
            """)
        .param("id", UUID.randomUUID())
        .param("familyId", UUID.randomUUID())
        .param("hash", hash)
        .param("type", principalType)
        .param("tenantId", tenantId, Types.VARCHAR)
        .param("issuedAt", OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC))
        .param("expiresAt", OffsetDateTime.ofInstant(NOW.plusSeconds(60), ZoneOffset.UTC))
        .update();
  }

  @Test
  void insertedTokenIsFoundByItsHashOnly() {
    final RefreshTokenRecord token = tenantToken(randomHash(), UUID.randomUUID(), NOW.plus(Duration.ofDays(30)));

    store.insert(token);

    assertEquals(token, store.findByHash(token.tokenHash()).orElseThrow());
    assertTrue(store.findByHash(randomHash()).isEmpty());
  }

  @Test
  void platformPrincipalRoundTripsWithoutATenant() {
    final RefreshTokenRecord token = RefreshTokenRecord.issued(
        UUID.randomUUID(), UUID.randomUUID(), randomHash(), new RefreshPrincipal.OfPlatformUser("root-1"),
        NOW, NOW.plus(Duration.ofDays(30)), ClientContext.UNKNOWN);

    store.insert(token);

    assertEquals(token, store.findByHash(token.tokenHash()).orElseThrow());
  }

  @Test
  void consumeActiveMarksTheTokenExchangedAndReturnsIt() {
    final RefreshTokenRecord token = tenantToken(randomHash(), UUID.randomUUID(), NOW.plus(Duration.ofDays(30)));
    store.insert(token);

    final RefreshTokenRecord consumed = store.consumeActive(token.tokenHash(), TENANT_USER, NOW.plusSeconds(60)).orElseThrow();

    assertEquals(NOW.plusSeconds(60), consumed.rotatedAt());
    assertEquals(token.familyId(), consumed.familyId());
    assertTrue(store.consumeActive(token.tokenHash(), TENANT_USER, NOW.plusSeconds(61)).isEmpty(),
        "a token can be exchanged only once");
  }

  @Test
  void exactlyOneOfManyConcurrentConsumersWins() throws Exception {
    final RefreshTokenRecord token = tenantToken(randomHash(), UUID.randomUUID(), NOW.plus(Duration.ofDays(1)));
    store.insert(token);
    final int contenders = 24;
    final ExecutorService pool = Executors.newFixedThreadPool(contenders);
    final CountDownLatch start = new CountDownLatch(1);
    try {
      final List<Future<Boolean>> outcomes = new ArrayList<>();
      for (int i = 0; i < contenders; i++) {
        outcomes.add(pool.submit(() -> {
          start.await();
          return store.consumeActive(token.tokenHash(), TENANT_USER, NOW).isPresent();
        }));
      }
      start.countDown();

      int winners = 0;
      for (final Future<Boolean> outcome : outcomes) {
        if (outcome.get(30, TimeUnit.SECONDS)) {
          winners++;
        }
      }

      assertEquals(1, winners);
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void consumeActiveIgnoresTokensOfTheOtherPrincipalType() {
    final RefreshTokenRecord token = tenantToken(randomHash(), UUID.randomUUID(), NOW.plus(Duration.ofDays(30)));
    store.insert(token);

    assertTrue(store.consumeActive(token.tokenHash(), TokenClaims.PrincipalType.PLATFORM_USER, NOW.plusSeconds(1)).isEmpty());
    assertTrue(store.consumeActive(token.tokenHash(), TENANT_USER, NOW.plusSeconds(2)).isPresent(),
        "an attempt with the wrong type must not consume the token");
  }

  @Test
  void tokenCannotBeConsumedAtOrAfterItsExpiry() {
    final RefreshTokenRecord token = tenantToken(randomHash(), UUID.randomUUID(), NOW.plusSeconds(60));
    store.insert(token);

    assertTrue(store.consumeActive(token.tokenHash(), TENANT_USER, NOW.plusSeconds(60)).isEmpty(), "expiry is exclusive");
    assertTrue(store.consumeActive(token.tokenHash(), TENANT_USER, NOW.plusSeconds(3600)).isEmpty());
  }

  @Test
  void tokenCanBeConsumedJustBeforeItsExpiry() {
    final RefreshTokenRecord token = tenantToken(randomHash(), UUID.randomUUID(), NOW.plusSeconds(60));
    store.insert(token);

    assertTrue(store.consumeActive(token.tokenHash(), TENANT_USER, NOW.plusSeconds(59)).isPresent());
  }

  @Test
  void revokedTokenCannotBeConsumed() {
    final UUID family = UUID.randomUUID();
    final RefreshTokenRecord token = tenantToken(randomHash(), family, NOW.plus(Duration.ofDays(30)));
    store.insert(token);

    store.revokeFamily(family, NOW);

    assertTrue(store.consumeActive(token.tokenHash(), TENANT_USER, NOW.plusSeconds(1)).isEmpty());
  }

  @Test
  void revokeFamilyRevokesOnlyThatFamily() {
    final UUID familyA = UUID.randomUUID();
    final UUID familyB = UUID.randomUUID();
    final RefreshTokenRecord a1 = tenantToken(randomHash(), familyA, NOW.plus(Duration.ofDays(30)));
    final RefreshTokenRecord a2 = tenantToken(randomHash(), familyA, NOW.plus(Duration.ofDays(30)));
    final RefreshTokenRecord b1 = tenantToken(randomHash(), familyB, NOW.plus(Duration.ofDays(30)));
    store.insert(a1);
    store.insert(a2);
    store.insert(b1);

    assertEquals(2, store.revokeFamily(familyA, NOW));

    assertEquals(0, store.revokeFamily(familyA, NOW), "already revoked tokens are not counted again");
    assertTrue(store.findByHash(a1.tokenHash()).orElseThrow().isRevoked());
    assertTrue(store.findByHash(a2.tokenHash()).orElseThrow().isRevoked());
    assertFalse(store.findByHash(b1.tokenHash()).orElseThrow().isRevoked());
  }

  @Test
  void revokeAllOfRevokesEveryLiveTokenOfThatPrincipalOnly() {
    final String tenantId = "tenant-" + UUID.randomUUID();
    final RefreshPrincipal target = new RefreshPrincipal.OfTenantUser("user-" + UUID.randomUUID(), tenantId);
    final RefreshPrincipal bystander = new RefreshPrincipal.OfTenantUser("user-" + UUID.randomUUID(), tenantId);
    final RefreshTokenRecord first = tokenFor(target);
    final RefreshTokenRecord second = tokenFor(target);
    final RefreshTokenRecord other = tokenFor(bystander);
    store.insert(first);
    store.insert(second);
    store.insert(other);

    assertEquals(2, store.revokeAllOf(TENANT_USER, target.id(), NOW));

    assertEquals(0, store.revokeAllOf(TENANT_USER, target.id(), NOW), "already revoked tokens are not counted again");
    assertTrue(store.findByHash(first.tokenHash()).orElseThrow().isRevoked());
    assertTrue(store.findByHash(second.tokenHash()).orElseThrow().isRevoked());
    assertFalse(store.findByHash(other.tokenHash()).orElseThrow().isRevoked());
  }

  @Test
  void revokeAllOfTenantRevokesEveryLiveTokenOfThatTenantOnly() {
    final String tenantA = "tenant-" + UUID.randomUUID();
    final String tenantB = "tenant-" + UUID.randomUUID();
    final RefreshTokenRecord a1 = tokenFor(new RefreshPrincipal.OfTenantUser("user-" + UUID.randomUUID(), tenantA));
    final RefreshTokenRecord a2 = tokenFor(new RefreshPrincipal.OfTenantUser("user-" + UUID.randomUUID(), tenantA));
    final RefreshTokenRecord b = tokenFor(new RefreshPrincipal.OfTenantUser("user-" + UUID.randomUUID(), tenantB));
    final RefreshTokenRecord platform = tokenFor(new RefreshPrincipal.OfPlatformUser("root-" + UUID.randomUUID()));
    store.insert(a1);
    store.insert(a2);
    store.insert(b);
    store.insert(platform);

    assertEquals(2, store.revokeAllOfTenant(tenantA, NOW));

    assertTrue(store.findByHash(a1.tokenHash()).orElseThrow().isRevoked());
    assertTrue(store.findByHash(a2.tokenHash()).orElseThrow().isRevoked());
    assertFalse(store.findByHash(b.tokenHash()).orElseThrow().isRevoked());
    assertFalse(store.findByHash(platform.tokenHash()).orElseThrow().isRevoked());
  }

  @Test
  void revocationIndexesExist() {
    final List<String> indexes = jdbc
        .sql("SELECT indexname FROM pg_indexes WHERE tablename = 'refresh_tokens'")
        .query(String.class)
        .list();

    assertTrue(indexes.containsAll(List.of("idx_refresh_tokens_principal", "idx_refresh_tokens_tenant")),
        "indexes were: " + indexes);
  }

  @Test
  void duplicateHashIsRejected() {
    final String hash = randomHash();
    store.insert(tenantToken(hash, UUID.randomUUID(), NOW.plus(Duration.ofDays(30))));

    assertThrows(DataIntegrityViolationException.class,
        () -> store.insert(tenantToken(hash, UUID.randomUUID(), NOW.plus(Duration.ofDays(30)))));
  }

  @Test
  void schemaRejectsATenantUserWithoutATenant() {
    assertThrows(DataIntegrityViolationException.class, () -> insertRaw(randomHash(), "TENANT_USER", null));
  }

  @Test
  void schemaRejectsAPlatformUserWithATenant() {
    assertThrows(DataIntegrityViolationException.class, () -> insertRaw(randomHash(), "PLATFORM_USER", "tenant-1"));
  }

  @Test
  void schemaRejectsAMalformedHash() {
    assertThrows(DataIntegrityViolationException.class, () -> insertRaw("not-a-sha256", "TENANT_USER", "tenant-1"));
  }
}
