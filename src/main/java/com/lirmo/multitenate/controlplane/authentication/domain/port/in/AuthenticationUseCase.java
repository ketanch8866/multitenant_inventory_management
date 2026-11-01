package com.lirmo.multitenate.controlplane.authentication.domain.port.in;

import com.lirmo.multitenate.controlplane.authentication.domain.models.ClientContext;
import com.lirmo.multitenate.controlplane.authentication.web.dto.LoginRequest;
import com.lirmo.multitenate.controlplane.authentication.web.dto.LoginResponse;
import com.lirmo.multitenate.controlplane.authentication.web.dto.RefreshTokenRequest;

public interface AuthenticationUseCase {
  LoginResponse login(LoginRequest request, ClientContext client);

  LoginResponse refresh(RefreshTokenRequest request, ClientContext client);
}
