package com.lirmo.multitenate.controlplane.authentication.web.controller;

import com.lirmo.multitenate.controlplane.authentication.application.service.PlatformAuthenticationService;
import com.lirmo.multitenate.controlplane.authentication.domain.port.in.AuthenticationUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * "Log out everywhere": ends every session of the caller. Unlike plain logout it needs a valid access token.
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class SessionController {

  private final AuthenticationUseCase authenticationUseCase;
  private final PlatformAuthenticationService platformAuthenticationService;

  @DeleteMapping("/sessions")
  public ResponseEntity<Void> endAllMySessions(final Authentication authentication) {
    this.authenticationUseCase.logoutEverywhere(authentication.getName());
    return ResponseEntity.noContent().build();
  }

  @DeleteMapping("/platform/sessions")
  @PreAuthorize("hasAuthority('ROLE_PLATFORM_ADMIN')")
  public ResponseEntity<Void> endAllMyPlatformSessions(final Authentication authentication) {
    this.platformAuthenticationService.logoutEverywhere(authentication.getName());
    return ResponseEntity.noContent().build();
  }
}
