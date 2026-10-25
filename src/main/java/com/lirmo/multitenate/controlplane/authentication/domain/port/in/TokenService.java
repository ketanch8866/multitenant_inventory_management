package com.lirmo.multitenate.controlplane.authentication.domain.port.in;

import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;
import com.lirmo.multitenate.shared.exception.UnauthorizedException;

import java.util.Set;

public interface TokenService {

  String generateAccessToken(String userId, String tenantId, Set<String> roles, TokenClaims.PrincipalType type);

  String generateRefreshToken(String userId, String tenantId, Set<String> roles, TokenClaims.PrincipalType type);

  /**
   * Verifies the token and accepts it only if it is an access token.
   */
  TokenClaims parseAccessToken(String token) throws UnauthorizedException;

  /**
   * Verifies the token and accepts it only if it is a refresh token.
   */
  TokenClaims parseRefreshToken(String token) throws UnauthorizedException;

}
