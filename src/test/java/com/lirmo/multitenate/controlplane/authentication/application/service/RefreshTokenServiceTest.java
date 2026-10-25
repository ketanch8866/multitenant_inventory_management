package com.lirmo.multitenate.controlplane.authentication.application.service;

import com.lirmo.multitenate.controlplane.authentication.application.service.support.RefreshTokenCodec;
import com.lirmo.multitenate.controlplane.authentication.configuration.JwtProperties;
import com.lirmo.multitenate.controlplane.authentication.domain.models.ClientContext;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshPrincipal;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRecord;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRotation;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRotation.Reason;
import com.lirmo.multitenate.controlplane.authentication.domain.port.out.RefreshTokenStore;
import com.lirmo.multitenate.shared.id.IdGenerator;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefreshTokenServiceTest {

  private static final Instant START = Instant.parse("2026-10-24T10:00:00Z");
  private static final Duration LIFETIME = Duration.ofDays(30);
  private static final ClientContext CLIENT = new ClientContext("203.0.113.7", "JUnit");
  private static final RefreshPrincipal TENANT_USER = new RefreshPrincipal.OfTenantUser("user-1", "tenant-1");

  private final MutableClock clock = new MutableClock(START);
  private final InMemoryRefreshTokenStore store = new InMemoryRefreshTokenStore();
  private final RefreshTokenCodec codec = new RefreshTokenCodec();
  private final RefreshTokenService service = new RefreshTokenService(
      this.store,
      this.codec,
      new SequentialIdGenerator(),
      JwtProperties.builder()
          .privateKeyPem("not-used")
          .publicKeyPem("not-used")
          .accessTokenExpiration(Duration.ofMinutes(15))
          .refreshTokenExpiration(LIFETIME)
          .build(),
      this.clock);

  @Test
  void issuedTokenIsOpaqueAndOnlyItsHashIsStored() {
    final String rawToken = this.service.issue(TENANT_USER, CLIENT);

    assertTrue(this.codec.isWellFormed(rawToken));
    final RefreshTokenRecord stored = this.store.only();
    assertEquals(this.codec.hash(rawToken), stored.tokenHash());
    assertNotEquals(rawToken, stored.tokenHash());
    assertEquals(START.plus(LIFETIME), stored.expiresAt());
    assertEquals(TENANT_USER, stored.principal());
    assertEquals(CLIENT, stored.client());
  }

  @Test
  void rotationIssuesASuccessorInTheSameFamilyWithTheSameAbsoluteExpiry() {
    final String first = this.service.issue(TENANT_USER, CLIENT);
    final UUID family = this.store.only().familyId();
    this.clock.advance(Duration.ofDays(1));

    final RefreshTokenRotation.Rotated rotated = assertInstanceOf(
        RefreshTokenRotation.Rotated.class, this.service.rotate(first, CLIENT));

    assertNotEquals(first, rotated.newRawToken());
    assertEquals(family, rotated.familyId());
    assertEquals(TENANT_USER, rotated.principal());
    final RefreshTokenRecord old = recordOf(first);
    final RefreshTokenRecord successor = recordOf(rotated.newRawToken());
    assertEquals(START.plus(Duration.ofDays(1)), old.rotatedAt());
    assertFalse(successor.isRotated());
    assertEquals(family, successor.familyId());
    assertEquals(old.expiresAt(), successor.expiresAt(), "refreshing must not extend the session");
  }

  @Test
  void aRotationChainKeepsWorking() {
    String current = this.service.issue(TENANT_USER, CLIENT);

    for (int i = 0; i < 5; i++) {
      current = assertInstanceOf(RefreshTokenRotation.Rotated.class, this.service.rotate(current, CLIENT))
          .newRawToken();
    }

    assertEquals(6, this.store.size());
  }

  @Test
  void reusingAnExchangedTokenRevokesTheWholeFamily() {
    final String first = this.service.issue(TENANT_USER, CLIENT);
    final RefreshTokenRotation.Rotated second = assertInstanceOf(
        RefreshTokenRotation.Rotated.class, this.service.rotate(first, CLIENT));

    assertEquals(new RefreshTokenRotation.Rejected(Reason.REUSE_DETECTED), this.service.rotate(first, CLIENT));

    assertEquals(new RefreshTokenRotation.Rejected(Reason.REVOKED),
        this.service.rotate(second.newRawToken(), CLIENT),
        "the legitimate successor dies with its family");
    assertEquals(new RefreshTokenRotation.Rejected(Reason.REVOKED),
        this.service.rotate(first, CLIENT),
        "a replay after revocation is just a revoked token");
    assertTrue(this.store.all().stream().allMatch(RefreshTokenRecord::isRevoked));
  }

  @Test
  void reuseInOneFamilyLeavesOtherFamiliesAlone() {
    final String victimToken = this.service.issue(TENANT_USER, CLIENT);
    final String bystanderToken = this.service.issue(new RefreshPrincipal.OfTenantUser("user-2", "tenant-1"), CLIENT);
    this.service.rotate(victimToken, CLIENT);
    this.service.rotate(victimToken, CLIENT);

    assertInstanceOf(RefreshTokenRotation.Rotated.class, this.service.rotate(bystanderToken, CLIENT));
  }

  @Test
  void unknownAndMalformedTokensAreRefusedWithoutTouchingTheStore() {
    final RefreshTokenRotation unknown = new RefreshTokenRotation.Rejected(Reason.UNKNOWN);

    assertEquals(unknown, this.service.rotate("short", CLIENT));
    assertEquals(unknown, this.service.rotate(null, CLIENT));
    assertEquals(unknown, this.service.rotate(this.codec.newToken(), CLIENT));
    assertEquals(0, this.store.size());
  }

  @Test
  void anExpiredTokenIsRefusedAndItsFamilyIsLeftAlone() {
    final String rawToken = this.service.issue(TENANT_USER, CLIENT);
    this.clock.advance(LIFETIME.plusDays(1));

    assertEquals(new RefreshTokenRotation.Rejected(Reason.EXPIRED), this.service.rotate(rawToken, CLIENT));

    assertFalse(this.store.only().isRevoked());
  }

  @Test
  void aTokenIsNoLongerValidExactlyWhenItExpires() {
    final String rawToken = this.service.issue(TENANT_USER, CLIENT);
    this.clock.advance(LIFETIME);

    assertEquals(new RefreshTokenRotation.Rejected(Reason.EXPIRED), this.service.rotate(rawToken, CLIENT));
  }

  @Test
  void platformPrincipalSurvivesRotation() {
    final RefreshPrincipal platformUser = new RefreshPrincipal.OfPlatformUser("root-1");
    final String first = this.service.issue(platformUser, CLIENT);

    final RefreshTokenRotation.Rotated rotated = assertInstanceOf(
        RefreshTokenRotation.Rotated.class, this.service.rotate(first, CLIENT));

    assertEquals(platformUser, rotated.principal());
  }

  private RefreshTokenRecord recordOf(final String rawToken) {
    return this.store.findByHash(this.codec.hash(rawToken)).orElseThrow();
  }

  private static final class MutableClock extends Clock {

    private Instant now;

    private MutableClock(final Instant start) {
      this.now = start;
    }

    private void advance(final Duration duration) {
      this.now = this.now.plus(duration);
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(final ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return this.now;
    }
  }

  private static final class SequentialIdGenerator implements IdGenerator {

    private long next;

    @Override
    public UUID newId() {
      this.next++;
      return new UUID(0L, this.next);
    }
  }

  private static final class InMemoryRefreshTokenStore implements RefreshTokenStore {

    private final Map<String, RefreshTokenRecord> byHash = new LinkedHashMap<>();

    @Override
    public void insert(final RefreshTokenRecord token) {
      if (this.byHash.putIfAbsent(token.tokenHash(), token) != null) {
        throw new IllegalStateException("duplicate token hash");
      }
    }

    @Override
    public Optional<RefreshTokenRecord> consumeActive(final String tokenHash, final Instant now) {
      final RefreshTokenRecord token = this.byHash.get(tokenHash);
      if (token == null || token.isRotated() || token.isRevoked() || token.isExpiredAt(now)) {
        return Optional.empty();
      }
      final RefreshTokenRecord rotated = copyOf(token, now, token.revokedAt());
      this.byHash.put(tokenHash, rotated);
      return Optional.of(rotated);
    }

    @Override
    public Optional<RefreshTokenRecord> findByHash(final String tokenHash) {
      return Optional.ofNullable(this.byHash.get(tokenHash));
    }

    @Override
    public int revokeFamily(final UUID familyId, final Instant now) {
      int revoked = 0;
      for (final Map.Entry<String, RefreshTokenRecord> entry : this.byHash.entrySet()) {
        final RefreshTokenRecord token = entry.getValue();
        if (token.familyId().equals(familyId) && !token.isRevoked()) {
          entry.setValue(copyOf(token, token.rotatedAt(), now));
          revoked++;
        }
      }
      return revoked;
    }

    private int size() {
      return this.byHash.size();
    }

    private List<RefreshTokenRecord> all() {
      return new ArrayList<>(this.byHash.values());
    }

    private RefreshTokenRecord only() {
      assertEquals(1, this.byHash.size());
      return this.byHash.values().iterator().next();
    }

    private static RefreshTokenRecord copyOf(final RefreshTokenRecord token, final Instant rotatedAt,
                                             final Instant revokedAt) {
      return new RefreshTokenRecord(token.id(), token.familyId(), token.tokenHash(), token.principal(),
          token.issuedAt(), token.expiresAt(), rotatedAt, revokedAt, token.client());
    }
  }
}
