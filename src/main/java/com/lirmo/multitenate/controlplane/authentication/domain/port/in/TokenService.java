package com.lirmo.multitenate.controlplane.authentication.domain.port.in;

import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;
import com.lirmo.multitenate.shared.exception.UnauthorizedException;

import java.util.Set;

public interface TokenService {

  String generateAccessToken(String userId, String tenantId, Set<String> roles,TokenClaims.PrincipalType type);

  String generateRefreshToken(String userId, String tenantId, Set<String> roles,TokenClaims.PrincipalType type);

  TokenClaims parseClaims(String token) throws UnauthorizedException;

}
