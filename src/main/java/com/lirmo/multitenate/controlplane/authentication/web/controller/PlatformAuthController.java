package com.lirmo.multitenate.controlplane.authentication.web.controller;

import com.lirmo.multitenate.controlplane.authentication.application.service.PlatformAuthenticationService;
import com.lirmo.multitenate.controlplane.authentication.web.dto.PlatformLoginRequest;
import com.lirmo.multitenate.controlplane.authentication.web.dto.PlatformLoginResponse;
import com.lirmo.multitenate.controlplane.authentication.web.dto.RefreshTokenRequest;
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
  public ResponseEntity<PlatformLoginResponse> login(@Valid @RequestBody final PlatformLoginRequest request) {
    return ResponseEntity.ok(this.service.login(request));
  }

  @PostMapping("/refresh")
  public ResponseEntity<PlatformLoginResponse> refresh(@Valid @RequestBody final RefreshTokenRequest request) {
    return ResponseEntity.ok(this.service.refresh(request));
  }
}