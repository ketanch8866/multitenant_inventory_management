package com.lirmo.multitenate.controlplane.authentication.web.controller;


import com.lirmo.multitenate.controlplane.authentication.domain.port.in.AuthenticationUseCase;
import com.lirmo.multitenate.controlplane.authentication.web.dto.LoginRequest;
import com.lirmo.multitenate.controlplane.authentication.web.dto.LoginResponse;
import com.lirmo.multitenate.controlplane.authentication.web.dto.RefreshTokenRequest;
import com.lirmo.multitenate.controlplane.authentication.web.support.RequestClientContext;
import com.lirmo.multitenate.shared.response.ApiMessage;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

  private final AuthenticationUseCase authenticationUseCase;

  @PostMapping("/login")
  @ApiMessage("Login successful.")
  public ResponseEntity<LoginResponse> login(@Valid @RequestBody final LoginRequest request,
                                             final HttpServletRequest httpRequest) {
    return ResponseEntity.ok(this.authenticationUseCase.login(request, RequestClientContext.of(httpRequest)));
  }

  @PostMapping("/refresh-token")
  @ApiMessage("Token refreshed successfully.")
  public ResponseEntity<LoginResponse> refresh(@Valid @RequestBody final RefreshTokenRequest request,
                                               final HttpServletRequest httpRequest) {
    return ResponseEntity.ok(this.authenticationUseCase.refresh(request, RequestClientContext.of(httpRequest)));
  }

  /**
   * Public on purpose: the refresh token is the credential, and an expired access token must not block logging out.
   */
  @PostMapping("/logout")
  public ResponseEntity<Void> logout(@Valid @RequestBody final RefreshTokenRequest request) {
    this.authenticationUseCase.logout(request);
    return ResponseEntity.noContent().build();
  }
}
