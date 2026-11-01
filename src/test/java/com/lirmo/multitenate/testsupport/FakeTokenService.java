package com.lirmo.multitenate.testsupport;

import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;
import com.lirmo.multitenate.controlplane.authentication.domain.port.in.TokenService;
import com.lirmo.multitenate.shared.exception.UnauthorizedException;

import java.util.Set;
import java.util.TreeSet;

/**
 * Access tokens as readable strings ("access|n|user|tenant|TYPE|roles"), so service tests can look inside them without
 * RSA keys. The real JWT format is covered by JwtTokenServiceTest.
 */
public final class FakeTokenService implements TokenService {

  private int issued;

  @Override
  public String generateAccessToken(final String userId, final String tenantId, final Set<String> roles,
                                    final TokenClaims.PrincipalType type) {
    this.issued++;
    return "access|%d|%s|%s|%s|%s".formatted(this.issued, userId, tenantId, type, String.join(",", new TreeSet<>(roles)));
  }

  @Override
  public TokenClaims parseAccessToken(final String token) {
    final String[] parts = token.split("\\|", -1);
    if (parts.length != 6 || !"access".equals(parts[0])) {
      throw new UnauthorizedException("not an access token");
    }
    final Set<String> roles = parts[5].isEmpty() ? Set.of() : Set.of(parts[5].split(","));
    return new TokenClaims(parts[2], parts[3], roles, TokenClaims.PrincipalType.valueOf(parts[4]), "jti-" + parts[1]);
  }
}
