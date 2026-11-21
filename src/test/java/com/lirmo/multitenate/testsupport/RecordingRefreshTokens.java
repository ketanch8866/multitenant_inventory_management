package com.lirmo.multitenate.testsupport;

import com.lirmo.multitenate.controlplane.authentication.domain.models.ClientContext;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshPrincipal;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRotation;
import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;
import com.lirmo.multitenate.controlplane.authentication.domain.port.in.RefreshTokenUseCase;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Remembers which sessions were ended; every other operation is a bug in the code under test.
 */
public final class RecordingRefreshTokens implements RefreshTokenUseCase {

  /**
   * Entries look like "TENANT_USER:user-1".
   */
  public final List<String> revokedSessions = new ArrayList<>();
  public final List<String> revokedTenants = new ArrayList<>();

  @Override
  public void revokeSessionsOf(final TokenClaims.PrincipalType principalType, final String principalId) {
    this.revokedSessions.add(principalType + ":" + principalId);
  }

  @Override
  public void revokeSessionsOfTenant(final String tenantId) {
    this.revokedTenants.add(tenantId);
  }

  @Override
  public String issue(final RefreshPrincipal principal, final ClientContext client) {
    throw new UnsupportedOperationException();
  }

  @Override
  public RefreshTokenRotation rotate(final String rawToken, final TokenClaims.PrincipalType expectedType,
                                     final ClientContext client) {
    throw new UnsupportedOperationException();
  }

  @Override
  public void revokeFamily(final UUID familyId) {
    throw new UnsupportedOperationException();
  }

  @Override
  public void logout(final String rawToken, final TokenClaims.PrincipalType expectedType) {
    throw new UnsupportedOperationException();
  }
}
