package com.lirmo.multitenate.controlplane.tenant.web.controller;


import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.*;
import com.lirmo.multitenate.controlplane.tenant.web.dto.CreateTenantRequest;
import com.lirmo.multitenate.controlplane.tenant.web.dto.TenantResponse;
import com.lirmo.multitenate.controlplane.tenant.web.dto.UpdateTenantRequest;
import com.lirmo.multitenate.controlplane.tenant.web.mapper.TenantWebMapper;
import com.lirmo.multitenate.shared.response.PagedResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/platform/tenants")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('ROLE_PLATFORM_ADMIN')")
public class TenantController {

  private final CreateTenantUseCase createTenantUseCase;
  private final UpdateTenantUseCase updateTenantUseCase;
  private final GetTenantUseCase getTenantUseCase;
  private final ActivateTenantUseCase activateTenantUseCase;
  private final SuspendTenantUseCase suspendTenantUseCase;
  private final DeactivateTenantUseCase deactivateTenantUseCase;
  private final RetryProvisioningUseCase retryProvisioningUseCase;
  private final AbandonProvisioningUseCase abandonProvisioningUseCase;
  private final DeleteTenantUseCase deleteTenantUseCase;
  private final TenantWebMapper mapper;

  @PostMapping
  public ResponseEntity<TenantResponse> createTenant(@Valid @RequestBody final CreateTenantRequest request,
                                                     final Authentication authentication) {
    final Tenant created = this.createTenantUseCase.createTenant(this.mapper.toCommand(request, authentication.getName()));
    return ResponseEntity.accepted()
        .location(URI.create("/api/v1/platform/tenants/" + created.getId()))
        .body(TenantResponse.from(created));
  }

  @GetMapping("/{tenantId}")
  public ResponseEntity<TenantResponse> getTenant(@PathVariable final String tenantId) {
    return ResponseEntity.ok(TenantResponse.from(this.getTenantUseCase.getTenant(tenantId)));
  }

  @GetMapping
  public ResponseEntity<PagedResponse<TenantResponse>> listTenants(
      @RequestParam(defaultValue = "0") final int page,
      @RequestParam(defaultValue = "20") final int size) {
    final var result = this.getTenantUseCase.listTenants(page, size);
    return ResponseEntity.ok(PagedResponse.from(result, TenantResponse::from));
  }

  @PutMapping("/{tenantId}")
  public ResponseEntity<TenantResponse> updateTenant(@PathVariable final String tenantId,
                                                     @Valid @RequestBody final UpdateTenantRequest request,
                                                     final Authentication authentication) {
    final Tenant updated = this.updateTenantUseCase.updateTenant(this.mapper.toCommand(request, tenantId, authentication.getName()));
    return ResponseEntity.ok(TenantResponse.from(updated));
  }

  @PostMapping("/{tenantId}/activate")
  public ResponseEntity<TenantResponse> activate(@PathVariable final String tenantId, final Authentication authentication) {
    return ResponseEntity.ok(TenantResponse.from(this.activateTenantUseCase.activateTenant(tenantId, authentication.getName())));
  }

  @PostMapping("/{tenantId}/suspend")
  public ResponseEntity<TenantResponse> suspend(@PathVariable final String tenantId, final Authentication authentication) {
    return ResponseEntity.ok(TenantResponse.from(this.suspendTenantUseCase.suspendTenant(tenantId, authentication.getName())));
  }

  @PostMapping("/{tenantId}/deactivate")
  public ResponseEntity<TenantResponse> deactivate(@PathVariable final String tenantId, final Authentication authentication) {
    return ResponseEntity.ok(TenantResponse.from(this.deactivateTenantUseCase.deactivateTenant(tenantId, authentication.getName())));
  }

  @PostMapping("/{tenantId}/retry-provisioning")
  public ResponseEntity<TenantResponse> retryProvisioning(@PathVariable final String tenantId, final Authentication authentication) {
    return ResponseEntity.accepted()
        .body(TenantResponse.from(this.retryProvisioningUseCase.retryProvisioning(tenantId, authentication.getName())));
  }

  @PostMapping("/{tenantId}/abandon-provisioning")
  public ResponseEntity<Void> abandonProvisioning(@PathVariable final String tenantId, final Authentication authentication) {
    this.abandonProvisioningUseCase.abandonProvisioning(tenantId, authentication.getName());
    return ResponseEntity.noContent().build();
  }

  @DeleteMapping("/{tenantId}")
  public ResponseEntity<Void> deleteTenant(@PathVariable final String tenantId, final Authentication authentication) {
    this.deleteTenantUseCase.deleteTenant(tenantId, authentication.getName());
    return ResponseEntity.noContent().build();
  }
}
