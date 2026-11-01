package com.lirmo.multitenate.controlplane.authentication.application.service;

import com.lirmo.multitenate.controlplane.authentication.TokenTestSupport;
import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;
import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims.PrincipalType;
import com.lirmo.multitenate.shared.exception.UnauthorizedException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.util.Date;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtTokenServiceTest {

  private static final KeyPair KEYS = TokenTestSupport.newKeyPair();
  private static final KeyPair OTHER_KEYS = TokenTestSupport.newKeyPair();
  private static final String ISSUER = "lirmo-saas-app";
  private static final String TENANT_AUDIENCE = "multitenate-tenant-api";
  private static final String PLATFORM_AUDIENCE = "multitenate-platform-api";

  private final JwtTokenService service = TokenTestSupport.tokenService(KEYS);

  @Test
  void accessTokenRoundTrips() {
    final String token = this.service.generateAccessToken(
        "user-1", "tenant-a", Set.of("ROLE_USER", "ROLE_ADMINISTRATOR"), PrincipalType.TENANT_USER);

    final TokenClaims claims = this.service.parseAccessToken(token);

    assertEquals("user-1", claims.userId());
    assertEquals("tenant-a", claims.tenantId());
    assertEquals(Set.of("ROLE_USER", "ROLE_ADMINISTRATOR"), claims.roles());
    assertEquals(PrincipalType.TENANT_USER, claims.principalType());
    assertFalse(claims.tokenId().isBlank());
  }

  @Test
  void accessTokenLifetimeFollowsTheConfiguration() {
    final Claims claims = payloadOf(
        this.service.generateAccessToken("user-1", "tenant-a", Set.of(), PrincipalType.TENANT_USER));

    final long lifetimeSeconds = (claims.getExpiration().getTime() - claims.getIssuedAt().getTime()) / 1000;

    assertTrue(lifetimeSeconds >= 899 && lifetimeSeconds <= 901, "lifetime was " + lifetimeSeconds + "s");
  }

  @Test
  void everyIssuedTokenHasItsOwnId() {
    final String first = this.service.generateAccessToken("user-1", "tenant-a", Set.of(), PrincipalType.TENANT_USER);
    final String second = this.service.generateAccessToken("user-1", "tenant-a", Set.of(), PrincipalType.TENANT_USER);

    assertNotEquals(this.service.parseAccessToken(first).tokenId(), this.service.parseAccessToken(second).tokenId());
  }

  @Test
  void issuerAndAudienceFollowThePrincipalType() {
    final Claims tenant = payloadOf(
        this.service.generateAccessToken("user-1", "tenant-a", Set.of(), PrincipalType.TENANT_USER));
    final Claims platform = payloadOf(
        this.service.generateAccessToken("platform-1", "platform_tenant", Set.of(), PrincipalType.PLATFORM_USER));

    assertEquals(ISSUER, tenant.getIssuer());
    assertEquals(Set.of(TENANT_AUDIENCE), tenant.getAudience());
    assertEquals(Set.of(PLATFORM_AUDIENCE), platform.getAudience());
  }

  @Test
  void tokenWithoutTypeClaimIsRejected() {
    final String legacyToken = signedWith(KEYS, forgedToken(ISSUER, TENANT_AUDIENCE, null, inSeconds(300)));

    assertThrows(UnauthorizedException.class, () -> this.service.parseAccessToken(legacyToken));
  }

  @Test
  void aTokenMarkedAsRefreshIsRejected() {
    final String refreshJwt = signedWith(KEYS, forgedToken(ISSUER, TENANT_AUDIENCE, "refresh", inSeconds(300)));

    assertThrows(UnauthorizedException.class, () -> this.service.parseAccessToken(refreshJwt));
  }

  @Test
  void tokenFromAnotherIssuerIsRejected() {
    final String token = signedWith(KEYS, forgedToken("someone-else", TENANT_AUDIENCE, "access", inSeconds(300)));

    assertThrows(UnauthorizedException.class, () -> this.service.parseAccessToken(token));
  }

  @Test
  void audienceOfTheOtherPrincipalTypeIsRejected() {
    final String token = signedWith(KEYS, forgedToken(ISSUER, PLATFORM_AUDIENCE, "access", inSeconds(300)));

    assertThrows(UnauthorizedException.class, () -> this.service.parseAccessToken(token));
  }

  @Test
  void expiredTokenIsRejected() {
    final String token = signedWith(KEYS, forgedToken(ISSUER, TENANT_AUDIENCE, "access", inSeconds(-300)));

    assertThrows(UnauthorizedException.class, () -> this.service.parseAccessToken(token));
  }

  @Test
  void tokenThatExpiredWithinTheClockSkewIsStillAccepted() {
    final String token = signedWith(KEYS, forgedToken(ISSUER, TENANT_AUDIENCE, "access", inSeconds(-10)));

    assertEquals("user-1", this.service.parseAccessToken(token).userId());
  }

  @Test
  void tokenSignedWithAnotherKeyIsRejected() {
    final String token = signedWith(OTHER_KEYS, forgedToken(ISSUER, TENANT_AUDIENCE, "access", inSeconds(300)));

    assertThrows(UnauthorizedException.class, () -> this.service.parseAccessToken(token));
  }

  @Test
  void unsignedTokenIsRejected() {
    final String unsigned = forgedToken(ISSUER, TENANT_AUDIENCE, "access", inSeconds(300)).compact();

    assertThrows(UnauthorizedException.class, () -> this.service.parseAccessToken(unsigned));
  }

  @Test
  void malformedAndEmptyTokensAreRejected() {
    assertThrows(UnauthorizedException.class, () -> this.service.parseAccessToken("not-a-jwt"));
    assertThrows(UnauthorizedException.class, () -> this.service.parseAccessToken(""));
    assertThrows(UnauthorizedException.class, () -> this.service.parseAccessToken(null));
  }

  private static Claims payloadOf(final String token) {
    return Jwts.parser().verifyWith(KEYS.getPublic()).build().parseSignedClaims(token).getPayload();
  }

  private static Date inSeconds(final long seconds) {
    return new Date(System.currentTimeMillis() + seconds * 1000);
  }

  /** A tenant-user token as the service would issue it, with each claim under test controllable. */
  private static JwtBuilder forgedToken(final String issuer, final String audience, final String tokenUse,
                                        final Date expiration) {
    final JwtBuilder builder = Jwts.builder()
        .id("forged-1")
        .subject("user-1")
        .issuer(issuer)
        .audience().add(audience).and()
        .claim("tenant_id", "tenant-a")
        .claim("roles", "ROLE_USER")
        .claim("principal_type", "TENANT_USER")
        .issuedAt(new Date())
        .expiration(expiration);
    if (tokenUse != null) {
        builder.claim("token_use", tokenUse);
    }
    return builder;
  }

  private static String signedWith(final KeyPair signer, final JwtBuilder builder) {
    return builder.signWith(signer.getPrivate(), Jwts.SIG.RS512).compact();
  }
}
