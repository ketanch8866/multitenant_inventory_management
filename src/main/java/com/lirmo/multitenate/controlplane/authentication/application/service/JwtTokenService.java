package com.lirmo.multitenate.controlplane.authentication.application.service;


import com.lirmo.multitenate.controlplane.authentication.constants.JwtClaimNames;
import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;
import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenType;
import com.lirmo.multitenate.controlplane.authentication.domain.port.in.TokenService;
import com.lirmo.multitenate.controlplane.authentication.domain.port.out.RsaKeyProvider;
import com.lirmo.multitenate.controlplane.authentication.configuration.JwtProperties;
import com.lirmo.multitenate.shared.exception.UnauthorizedException;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.SecurityException;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class JwtTokenService implements TokenService {

  private static final String ISSUER = "lirmo-saas-app";
  private static final String ROLES_DELIMITER = ",";

  private final JwtProperties jwtProperties;
  private final RsaKeyProvider keyProvider;

  @Override
  public String generateAccessToken(@NotBlank final String userId,
                                     final String tenantId,
                                    final Set<String> roles,
                                    final TokenClaims.PrincipalType type
                                    ) {
    return buildToken(TokenType.ACCESS, userId, tenantId, roles,type);
  }

  @Override
  public String generateRefreshToken(@NotBlank final String userId,
                                      final String tenantId,
                                     final Set<String> roles, final TokenClaims.PrincipalType type) {
    return buildToken(TokenType.REFRESH, userId, tenantId, roles,type);
  }

  @Override
  public TokenClaims parseClaims(final String token) throws UnauthorizedException {
    final Claims claims = parseAndVerify(token);
    final String rolesRaw = claims.get(JwtClaimNames.ROLES, String.class);
    final Set<String> roles = Optional
        .ofNullable(rolesRaw)
        .filter(value -> !value.isBlank())
        .stream()
        .flatMap(value -> Arrays.stream(value.split(ROLES_DELIMITER)))
        .map(String::trim)
        .filter(role -> !role.isEmpty())
        .collect(Collectors.toUnmodifiableSet());
    final TokenClaims.PrincipalType type = TokenClaims.PrincipalType.valueOf(
        claims.get(JwtClaimNames.PRINCIPAL_TYPE, String.class));
    return new TokenClaims(
        claims.getSubject(),
        claims.get(JwtClaimNames.TENANT_ID, String.class),
        roles,
        type
    );
  }



  private String buildToken(final TokenType type,
                            final String userId,
                            final String tenantId,
                            final Set<String> roles, final TokenClaims.PrincipalType principalUserType) {
    final Date now = new Date();
    final Date expiration = new Date(now.getTime() + type.expirationOf(this.jwtProperties).toMillis());
    final String rolesClaim = roles == null ? "" : String.join(ROLES_DELIMITER, roles);

    return Jwts.builder()
        .subject(userId)
        .claims(Map.of(
            JwtClaimNames.TENANT_ID, tenantId,
            JwtClaimNames.ROLES,  rolesClaim,
            JwtClaimNames.PRINCIPAL_TYPE, principalUserType.name()
            ))
        .issuedAt(now)
        .expiration(expiration)
        .issuer(ISSUER)
        .signWith(this.keyProvider.privateKey(), Jwts.SIG.RS512)
        .compact();
  }

  private Claims parseAndVerify(final String token) throws UnauthorizedException {
    try {
      return Jwts.parser()
          .verifyWith(this.keyProvider.publicKey())
          .build()
          .parseSignedClaims(token)
          .getPayload();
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
      log.warn("Unexpected JWT validation failure", e);
      throw new UnauthorizedException("Invalid token", e);
    }
  }
}
