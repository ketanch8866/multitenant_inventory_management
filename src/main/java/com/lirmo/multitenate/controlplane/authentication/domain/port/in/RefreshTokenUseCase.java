package com.lirmo.multitenate.controlplane.authentication.domain.port.in;

import com.lirmo.multitenate.controlplane.authentication.domain.models.ClientContext;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshPrincipal;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRotation;

public interface RefreshTokenUseCase {

  /**
   * Starts a new token family (a login) and returns the raw token; only its hash is stored.
   */
  String issue(RefreshPrincipal principal, ClientContext client);

  /**
   * Exchanges a refresh token for its successor, or refuses it. Never throws because of a bad token.
   */
  RefreshTokenRotation rotate(String rawToken, ClientContext client);
}
