package com.lirmo.multitenate.controlplane.authentication.domain.port.in;

import com.lirmo.multitenate.controlplane.authentication.domain.models.ClientContext;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshPrincipal;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRotation;
import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;

import java.util.UUID;

public interface RefreshTokenUseCase {

  /**
   * Starts a new token family (a login) and returns the raw token; only its hash is stored.
   */
  String issue(RefreshPrincipal principal, ClientContext client);

  /**
   * Exchanges a refresh token for its successor, or refuses it. Only tokens of {@code expectedType} are considered:
   * any other token is simply unknown and is left untouched. Never throws because of a bad token.
   */
  RefreshTokenRotation rotate(String rawToken, TokenClaims.PrincipalType expectedType, ClientContext client);

  /**
   * Ends a session: every token of the family stops working.
   */
  void revokeFamily(UUID familyId);

  /**
   * Logs out: ends the session the token belongs to. Silent for tokens it does not recognise, so it reveals nothing.
   */
  void logout(String rawToken, TokenClaims.PrincipalType expectedType);

  /**
   * Ends every session of one user: password change, deletion, "log out everywhere".
   */
  void revokeSessionsOf(TokenClaims.PrincipalType principalType, String principalId);

  /**
   * Ends every session of every user of a tenant: suspension, deactivation, deletion.
   */
  void revokeSessionsOfTenant(String tenantId);
}
