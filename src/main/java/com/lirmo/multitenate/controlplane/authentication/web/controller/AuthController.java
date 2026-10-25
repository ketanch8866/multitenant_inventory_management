package com.lirmo.multitenate.controlplane.authentication.web.controller;


import com.lirmo.multitenate.controlplane.authentication.domain.port.in.AuthenticationUseCase;
import com.lirmo.multitenate.controlplane.authentication.web.dto.LoginRequest;
import com.lirmo.multitenate.controlplane.authentication.web.dto.LoginResponse;
import com.lirmo.multitenate.controlplane.authentication.web.dto.RefreshTokenRequest;
import com.lirmo.multitenate.shared.response.ApiMessage;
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
  public ResponseEntity<LoginResponse> login(@Valid @RequestBody final LoginRequest request) {
    return ResponseEntity.ok(this.authenticationUseCase.login(request));
  }

  @PostMapping("/refresh-token")
  @ApiMessage("Token refreshed successfully.")
  public ResponseEntity<LoginResponse> refresh(@Valid @RequestBody final RefreshTokenRequest request) {
    return ResponseEntity.ok(this.authenticationUseCase.refresh(request));
  }
}
