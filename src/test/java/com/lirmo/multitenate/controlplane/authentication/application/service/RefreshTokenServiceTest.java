package com.lirmo.multitenate.controlplane.authentication.application.service;

import com.lirmo.multitenate.controlplane.authentication.application.service.support.RefreshTokenCodec;
import com.lirmo.multitenate.controlplane.authentication.configuration.JwtProperties;
import com.lirmo.multitenate.controlplane.authentication.domain.models.ClientContext;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshPrincipal;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRecord;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRotation;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRotation.Reason;
import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims.PrincipalType;
import com.lirmo.multitenate.testsupport.InMemoryRefreshTokenStore;
import com.lirmo.multitenate.testsupport.MutableClock;
import com.lirmo.multitenate.testsupport.SequentialIdGenerator;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RefreshTokenServiceTest {

  private static final Instant START = Instant.parse("2026-10-24T10:00:00Z");
  private static final Duration LIFETIME = Duration.ofDays(30);
  private static final ClientContext CLIENT = new ClientContext("203.0.113.7", "JUnit");
  private static final RefreshPrincipal TENANT_USER = new RefreshPrincipal.OfTenantUser("user-1", "tenant-1");
  private static final PrincipalType TENANT = PrincipalType.TENANT_USER;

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
        RefreshTokenRotation.Rotated.class, this.service.rotate(first, TENANT, CLIENT));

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
      current = assertInstanceOf(RefreshTokenRotation.Rotated.class, this.service.rotate(current, TENANT, CLIENT))
          .newRawToken();
    }

    assertEquals(6, this.store.size());
  }

  @Test
  void reusingAnExchangedTokenRevokesTheWholeFamily() {
    final String first = this.service.issue(TENANT_USER, CLIENT);
    final RefreshTokenRotation.Rotated second = assertInstanceOf(
        RefreshTokenRotation.Rotated.class, this.service.rotate(first, TENANT, CLIENT));

    assertEquals(new RefreshTokenRotation.Rejected(Reason.REUSE_DETECTED), this.service.rotate(first, TENANT, CLIENT));

    assertEquals(new RefreshTokenRotation.Rejected(Reason.REVOKED),
        this.service.rotate(second.newRawToken(), TENANT, CLIENT),
        "the legitimate successor dies with its family");
    assertEquals(new RefreshTokenRotation.Rejected(Reason.REVOKED),
        this.service.rotate(first, TENANT, CLIENT),
        "a replay after revocation is just a revoked token");
    assertTrue(this.store.all().stream().allMatch(RefreshTokenRecord::isRevoked));
  }

  @Test
  void reuseInOneFamilyLeavesOtherFamiliesAlone() {
    final String victimToken = this.service.issue(TENANT_USER, CLIENT);
    final String bystanderToken = this.service.issue(new RefreshPrincipal.OfTenantUser("user-2", "tenant-1"), CLIENT);
    this.service.rotate(victimToken, TENANT, CLIENT);
    this.service.rotate(victimToken, TENANT, CLIENT);

    assertInstanceOf(RefreshTokenRotation.Rotated.class, this.service.rotate(bystanderToken, TENANT, CLIENT));
  }

  @Test
  void aTokenOfTheOtherPrincipalTypeIsUnknownAndLeftUntouched() {
    final String rawToken = this.service.issue(TENANT_USER, CLIENT);

    assertEquals(new RefreshTokenRotation.Rejected(Reason.UNKNOWN),
        this.service.rotate(rawToken, PrincipalType.PLATFORM_USER, CLIENT));

    assertInstanceOf(RefreshTokenRotation.Rotated.class, this.service.rotate(rawToken, TENANT, CLIENT));
  }

  @Test
  void presentingAnExchangedTokenToTheWrongEndpointDoesNotEndTheSession() {
    final String first = this.service.issue(TENANT_USER, CLIENT);
    final RefreshTokenRotation.Rotated second = assertInstanceOf(
        RefreshTokenRotation.Rotated.class, this.service.rotate(first, TENANT, CLIENT));

    assertEquals(new RefreshTokenRotation.Rejected(Reason.UNKNOWN),
        this.service.rotate(first, PrincipalType.PLATFORM_USER, CLIENT));

    assertInstanceOf(RefreshTokenRotation.Rotated.class, this.service.rotate(second.newRawToken(), TENANT, CLIENT));
  }

  @Test
  void revokingAFamilyEndsEveryTokenOfTheSession() {
    final String first = this.service.issue(TENANT_USER, CLIENT);
    final RefreshTokenRotation.Rotated second = assertInstanceOf(
        RefreshTokenRotation.Rotated.class, this.service.rotate(first, TENANT, CLIENT));

    this.service.revokeFamily(second.familyId());

    assertEquals(new RefreshTokenRotation.Rejected(Reason.REVOKED),
        this.service.rotate(second.newRawToken(), TENANT, CLIENT));
  }

  @Test
  void unknownAndMalformedTokensAreRefusedWithoutTouchingTheStore() {
    final RefreshTokenRotation unknown = new RefreshTokenRotation.Rejected(Reason.UNKNOWN);

    assertEquals(unknown, this.service.rotate("short", TENANT, CLIENT));
    assertEquals(unknown, this.service.rotate(null, TENANT, CLIENT));
    assertEquals(unknown, this.service.rotate(this.codec.newToken(), TENANT, CLIENT));
    assertEquals(0, this.store.size());
  }

  @Test
  void anExpiredTokenIsRefusedAndItsFamilyIsLeftAlone() {
    final String rawToken = this.service.issue(TENANT_USER, CLIENT);
    this.clock.advance(LIFETIME.plusDays(1));

    assertEquals(new RefreshTokenRotation.Rejected(Reason.EXPIRED), this.service.rotate(rawToken, TENANT, CLIENT));

    assertFalse(this.store.only().isRevoked());
  }

  @Test
  void aTokenIsNoLongerValidExactlyWhenItExpires() {
    final String rawToken = this.service.issue(TENANT_USER, CLIENT);
    this.clock.advance(LIFETIME);

    assertEquals(new RefreshTokenRotation.Rejected(Reason.EXPIRED), this.service.rotate(rawToken, TENANT, CLIENT));
  }

  @Test
  void platformPrincipalSurvivesRotation() {
    final RefreshPrincipal platformUser = new RefreshPrincipal.OfPlatformUser("root-1");
    final String first = this.service.issue(platformUser, CLIENT);

    final RefreshTokenRotation.Rotated rotated = assertInstanceOf(
        RefreshTokenRotation.Rotated.class, this.service.rotate(first, PrincipalType.PLATFORM_USER, CLIENT));

    assertEquals(platformUser, rotated.principal());
  }

  @Test
  void logoutEndsTheSessionTheTokenBelongsTo() {
    final String first = this.service.issue(TENANT_USER, CLIENT);
    final RefreshTokenRotation.Rotated second = assertInstanceOf(
        RefreshTokenRotation.Rotated.class, this.service.rotate(first, TENANT, CLIENT));

    this.service.logout(second.newRawToken(), TENANT);

    assertEquals(new RefreshTokenRotation.Rejected(Reason.REVOKED),
        this.service.rotate(second.newRawToken(), TENANT, CLIENT));
  }

  @Test
  void logoutIsSilentAndHarmlessForTokensItDoesNotRecognise() {
    final String rawToken = this.service.issue(TENANT_USER, CLIENT);

    this.service.logout("short", TENANT);
    this.service.logout(null, TENANT);
    this.service.logout(this.codec.newToken(), TENANT);
    this.service.logout(rawToken, PrincipalType.PLATFORM_USER);

    assertInstanceOf(RefreshTokenRotation.Rotated.class, this.service.rotate(rawToken, TENANT, CLIENT));
  }

  @Test
  void revokingTheSessionsOfAUserEndsAllHisLoginsButNobodyElses() {
    final String firstLogin = this.service.issue(TENANT_USER, CLIENT);
    final String secondLogin = this.service.issue(TENANT_USER, CLIENT);
    final String otherUser = this.service.issue(new RefreshPrincipal.OfTenantUser("user-2", "tenant-1"), CLIENT);

    this.service.revokeSessionsOf(TENANT, "user-1");

    final RefreshTokenRotation revoked = new RefreshTokenRotation.Rejected(Reason.REVOKED);
    assertEquals(revoked, this.service.rotate(firstLogin, TENANT, CLIENT));
    assertEquals(revoked, this.service.rotate(secondLogin, TENANT, CLIENT));
    assertInstanceOf(RefreshTokenRotation.Rotated.class, this.service.rotate(otherUser, TENANT, CLIENT));
  }

  @Test
  void revokingTheSessionsOfATenantEndsEveryUserOfThatTenantOnly() {
    final String inTenantOne = this.service.issue(new RefreshPrincipal.OfTenantUser("user-1", "tenant-1"), CLIENT);
    final String inTenantTwo = this.service.issue(new RefreshPrincipal.OfTenantUser("user-9", "tenant-2"), CLIENT);
    final String platform = this.service.issue(new RefreshPrincipal.OfPlatformUser("root-1"), CLIENT);

    this.service.revokeSessionsOfTenant("tenant-1");

    assertEquals(new RefreshTokenRotation.Rejected(Reason.REVOKED), this.service.rotate(inTenantOne, TENANT, CLIENT));
    assertInstanceOf(RefreshTokenRotation.Rotated.class, this.service.rotate(inTenantTwo, TENANT, CLIENT));
    assertInstanceOf(RefreshTokenRotation.Rotated.class,
        this.service.rotate(platform, PrincipalType.PLATFORM_USER, CLIENT));
  }

  private RefreshTokenRecord recordOf(final String rawToken) {
    return this.store.findByHash(this.codec.hash(rawToken)).orElseThrow();
  }
}
