package com.lirmo.multitenate.controlplane.tenant.web.controller;

import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.GetSchemaStatusUseCase;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.MigrateTenantSchemasUseCase;
import com.lirmo.multitenate.controlplane.tenant.web.dto.MigrationStartedResponse;
import com.lirmo.multitenate.controlplane.tenant.web.dto.SchemaStatusResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/tenant-schema")
@RequiredArgsConstructor
@Slf4j
@PreAuthorize("hasAuthority('ROLE_PLATFORM_ADMIN')")
public class TenantSchemaController {

  private final MigrateTenantSchemasUseCase migrateUseCase;
  private final GetSchemaStatusUseCase statusUseCase;

  @PostMapping("/migrations")
  public ResponseEntity<MigrationStartedResponse> start(final Authentication authentication) {
    final boolean started = this.migrateUseCase.startInBackground();
    log.info("Tenant schema migration requested - by: {}, started: {}", authentication.getName(), started);
    return ResponseEntity.accepted().body(new MigrationStartedResponse(started));
  }

  @GetMapping
  public ResponseEntity<SchemaStatusResponse> status() {
    return ResponseEntity.ok(SchemaStatusResponse.from(this.statusUseCase.status()));
  }
}
