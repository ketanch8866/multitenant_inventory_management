package com.lirmo.multitenate.controlplane.authentication.web.controller;

import com.lirmo.multitenate.controlplane.authentication.application.service.PlatformAuthenticationService;
import com.lirmo.multitenate.controlplane.authentication.web.dto.PlatformLoginRequest;
import com.lirmo.multitenate.controlplane.authentication.web.dto.PlatformLoginResponse;
import com.lirmo.multitenate.controlplane.authentication.web.dto.RefreshTokenRequest;
import com.lirmo.multitenate.controlplane.authentication.web.support.RequestClientContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Everything in here is reachable without a token, so it stays limited to logging in and refreshing.
 */
@RestController
@RequestMapping("/api/v1/platform/auth")
@RequiredArgsConstructor
public class PlatformAuthController {
  private final PlatformAuthenticationService service;

  @PostMapping("/login")
  public ResponseEntity<PlatformLoginResponse> login(@Valid @RequestBody final PlatformLoginRequest request,
                                                     final HttpServletRequest httpRequest) {
    return ResponseEntity.ok(this.service.login(request, RequestClientContext.of(httpRequest)));
  }

  @PostMapping("/refresh")
  public ResponseEntity<PlatformLoginResponse> refresh(@Valid @RequestBody final RefreshTokenRequest request,
                                                       final HttpServletRequest httpRequest) {
    return ResponseEntity.ok(this.service.refresh(request, RequestClientContext.of(httpRequest)));
  }

  /**
   * Public on purpose: the refresh token is the credential, and an expired access token must not block logging out.
   */
  @PostMapping("/logout")
  public ResponseEntity<Void> logout(@Valid @RequestBody final RefreshTokenRequest request) {
    this.service.logout(request);
    return ResponseEntity.noContent().build();
  }
}
