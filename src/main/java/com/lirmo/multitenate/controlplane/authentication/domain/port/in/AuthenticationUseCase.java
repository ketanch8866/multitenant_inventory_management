package com.lirmo.multitenate.controlplane.authentication.domain.port.in;

import com.lirmo.multitenate.controlplane.authentication.domain.models.ClientContext;
import com.lirmo.multitenate.controlplane.authentication.web.dto.LoginRequest;
import com.lirmo.multitenate.controlplane.authentication.web.dto.LoginResponse;
import com.lirmo.multitenate.controlplane.authentication.web.dto.RefreshTokenRequest;

public interface AuthenticationUseCase {
  LoginResponse login(LoginRequest request, ClientContext client);

  LoginResponse refresh(RefreshTokenRequest request, ClientContext client);

  /**
   * Ends the session the refresh token belongs to. Never fails because of the token.
   */
  void logout(RefreshTokenRequest request);

  /**
   * Ends every session of one tenant user.
   */
  void logoutEverywhere(String userId);
}
