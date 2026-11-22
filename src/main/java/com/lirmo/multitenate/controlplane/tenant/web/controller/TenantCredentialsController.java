package com.lirmo.multitenate.controlplane.tenant.web.controller;

import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.RotateTenantCredentialsUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/tenants/{tenantId}/db-credentials")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('ROLE_PLATFORM_ADMIN')")
public class TenantCredentialsController {

  private final RotateTenantCredentialsUseCase rotation;

  @PostMapping("/rotation")
  public ResponseEntity<Void> rotate(@PathVariable final String tenantId, final Authentication authentication) {
    this.rotation.rotate(tenantId, authentication.getName());
    return ResponseEntity.noContent().build();
  }
}
