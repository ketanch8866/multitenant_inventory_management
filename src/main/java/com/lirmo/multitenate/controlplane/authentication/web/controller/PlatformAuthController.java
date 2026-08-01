package com.lirmo.multitenate.controlplane.authentication.web.controller;

import com.lirmo.multitenate.controlplane.authentication.application.service.PlatformAuthenticationService;
import com.lirmo.multitenate.controlplane.authentication.web.dto.PlatformLoginRequest;
import com.lirmo.multitenate.controlplane.authentication.web.dto.PlatformLoginResponse;
import com.lirmo.multitenate.controlplane.authentication.web.dto.RefreshTokenRequest;
import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.CreatePlatformUserUseCase;
import com.lirmo.multitenate.controlplane.platformuser.web.dto.CreatePlatformUserRequest;
import com.lirmo.multitenate.controlplane.platformuser.web.dto.PlatformUserResponse;
import com.lirmo.multitenate.controlplane.platformuser.web.mapper.PlatformUserWebMapper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/auth")
@RequiredArgsConstructor
public class PlatformAuthController {
  private final PlatformAuthenticationService service;
  private final CreatePlatformUserUseCase createPlatformUserUseCase;
  private final PlatformUserWebMapper mapper;
  @PostMapping("/login")
  public ResponseEntity<PlatformLoginResponse> login(@Valid @RequestBody final PlatformLoginRequest request) {
    return ResponseEntity.ok(this.service.login(request));
  }

  @PostMapping("/refresh")
  public ResponseEntity<PlatformLoginResponse> refresh(@Valid @RequestBody final RefreshTokenRequest request) {
    return ResponseEntity.ok(this.service.refresh(request));
  }

  @PostMapping("/resister")
  public ResponseEntity<PlatformUserResponse> create(
      @Valid @RequestBody CreatePlatformUserRequest request
      ) {

    PlatformUser created = createPlatformUserUseCase.createPlatformUser(
        mapper.toCommand(request,"System"));

    return ResponseEntity.status(HttpStatus.CREATED)
        .body(PlatformUserResponse.from(created));
  }

}