package com.lirmo.multitenate.controlplane.authentication.application.service;


import com.lirmo.multitenate.controlplane.authentication.configuration.JwtProperties;
import com.lirmo.multitenate.controlplane.authentication.constants.JwtClaimNames;
import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;
import com.lirmo.multitenate.controlplane.authentication.domain.port.in.TokenService;
import com.lirmo.multitenate.controlplane.authentication.domain.port.out.RsaKeyProvider;
import com.lirmo.multitenate.shared.exception.UnauthorizedException;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.SecurityException;
import jakarta.validation.constraints.NotBlank;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Issues and verifies access tokens. Refresh tokens are opaque and live in {@link RefreshTokenService}.
 */
@Component
@Slf4j
public class JwtTokenService implements TokenService {

  private static final String ISSUER = "lirmo-saas-app";
  private static final String ACCESS_TOKEN_USE = "access";
  private static final String ROLES_DELIMITER = ",";
  private static final String INVALID_TOKEN = "Invalid token";
  private static final long CLOCK_SKEW_SECONDS = 30;
  private static final int TOKEN_ID_BYTES = 16;

  private final JwtProperties jwtProperties;
  private final RsaKeyProvider keyProvider;
  private final JwtParser parser;
  private final SecureRandom secureRandom = new SecureRandom();

  public JwtTokenService(final JwtProperties jwtProperties, final RsaKeyProvider keyProvider) {
    this.jwtProperties = jwtProperties;
    this.keyProvider = keyProvider;
    // Built once: the parser is immutable and thread-safe, so rebuilding it per request is pure overhead.
    this.parser = Jwts.parser()
        .verifyWith(keyProvider.publicKey())
        .requireIssuer(ISSUER)
        .clockSkewSeconds(CLOCK_SKEW_SECONDS)
        .build();
  }

  @Override
  public String generateAccessToken(@NotBlank final String userId,
                                    final String tenantId,
                                    final Set<String> roles,
                                    final TokenClaims.PrincipalType type) {
    final Date now = new Date();
    final Date expiration = new Date(now.getTime() + this.jwtProperties.accessTokenExpiration().toMillis());
    final String rolesClaim = roles == null ? "" : String.join(ROLES_DELIMITER, roles);

    return Jwts.builder()
        .id(newTokenId())
        .subject(userId)
        .claims(Map.of(
            JwtClaimNames.TENANT_ID, tenantId,
            JwtClaimNames.ROLES, rolesClaim,
            JwtClaimNames.PRINCIPAL_TYPE, type.name(),
            JwtClaimNames.TOKEN_USE, ACCESS_TOKEN_USE
        ))
        .audience().add(type.audience()).and()
        .issuedAt(now)
        .expiration(expiration)
        .issuer(ISSUER)
        .signWith(this.keyProvider.privateKey(), Jwts.SIG.RS512)
        .compact();
  }

  @Override
  public TokenClaims parseAccessToken(final String token) throws UnauthorizedException {
    final Claims claims = parseAndVerify(token);
    requireAccessTokenUse(claims);
    final TokenClaims.PrincipalType principalType = principalTypeOf(claims);
    requireAudience(claims, principalType);
    return new TokenClaims(
        claims.getSubject(),
        claims.get(JwtClaimNames.TENANT_ID, String.class),
        parseRoles(claims.get(JwtClaimNames.ROLES, String.class)),
        principalType,
        claims.getId()
    );
  }

  private void requireAccessTokenUse(final Claims claims) {
    final String actual = claims.get(JwtClaimNames.TOKEN_USE, String.class);
    if (!ACCESS_TOKEN_USE.equals(actual)) {
      log.warn("Token rejected - missing or wrong token_use, expected '{}'", ACCESS_TOKEN_USE);
      throw new UnauthorizedException(INVALID_TOKEN);
    }
  }

  private TokenClaims.PrincipalType principalTypeOf(final Claims claims) {
    final String raw = claims.get(JwtClaimNames.PRINCIPAL_TYPE, String.class);
    return Arrays.stream(TokenClaims.PrincipalType.values())
        .filter(candidate -> candidate.name().equals(raw))
        .findFirst()
        .orElseThrow(() -> new UnauthorizedException(INVALID_TOKEN));
  }

  private void requireAudience(final Claims claims, final TokenClaims.PrincipalType principalType) {
    final Set<String> audience = claims.getAudience();
    if (audience == null || !audience.equals(Set.of(principalType.audience()))) {
      log.warn("Token rejected - audience does not match principal type {}", principalType);
      throw new UnauthorizedException(INVALID_TOKEN);
    }
  }

  private Set<String> parseRoles(final String rolesRaw) {
    return Optional
        .ofNullable(rolesRaw)
        .filter(value -> !value.isBlank())
        .stream()
        .flatMap(value -> Arrays.stream(value.split(ROLES_DELIMITER)))
        .map(String::trim)
        .filter(role -> !role.isEmpty())
        .collect(Collectors.toUnmodifiableSet());
  }

  private String newTokenId() {
    final byte[] bytes = new byte[TOKEN_ID_BYTES];
    this.secureRandom.nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  private Claims parseAndVerify(final String token) throws UnauthorizedException {
    try {
      return this.parser.parseSignedClaims(token).getPayload();
    } catch (final ExpiredJwtException e) {
      throw new UnauthorizedException("Token has expired ", e);
    } catch (final UnsupportedJwtException e) {
      throw new UnauthorizedException("Token is not supported", e);
    } catch (final MalformedJwtException e) {
      throw new UnauthorizedException("Token is malformed", e);
    } catch (final SecurityException e) {
      throw new UnauthorizedException("Invalid JWT signature", e);
    } catch (final IllegalArgumentException e) {
      throw new UnauthorizedException("JWT claims string is empty", e);
    } catch (final JwtException e) {
      log.warn("Unexpected JWT validation failure: {}", e.getClass().getSimpleName());
      throw new UnauthorizedException(INVALID_TOKEN, e);
    }
  }
}
