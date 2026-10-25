package com.lirmo.multitenate.controlplane.authentication.application.service;


import com.lirmo.multitenate.configuration.tenantConfig.TenantContext;
import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;
import com.lirmo.multitenate.controlplane.authentication.domain.port.in.AuthenticationUseCase;
import com.lirmo.multitenate.controlplane.authentication.domain.port.in.TokenService;
import com.lirmo.multitenate.controlplane.authentication.domain.port.out.TenantLookupPort;
import com.lirmo.multitenate.controlplane.authentication.models.AuthenticatedUser;
import com.lirmo.multitenate.controlplane.authentication.web.dto.LoginRequest;
import com.lirmo.multitenate.controlplane.authentication.web.dto.LoginResponse;
import com.lirmo.multitenate.controlplane.authentication.web.dto.RefreshTokenRequest;
import com.lirmo.multitenate.controlplane.authentication.web.dto.UserSummary;
import com.lirmo.multitenate.controlplane.user.domain.model.UserRole;
import com.lirmo.multitenate.shared.exception.UnauthorizedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthenticationService implements AuthenticationUseCase {

  private static final String INVALID_CREDENTIALS_MESSAGE = "Invalid username or password or company code";

  private final AuthenticationManager authenticationManager;
  private final TokenService tokenService;
  private final CustomUserDetailsService userDetailsService;
  private final TenantLookupPort tenantLookupPort;

  @Override
  public LoginResponse login(final LoginRequest request) {
    try {
      final String tenantId = this.tenantLookupPort.resolveActiveTenantId(request.companyCode())
          .orElseThrow(() -> {
            log.warn("Login failed - unknown or inactive tenant companyCode: {}", request.companyCode());
            return new UnauthorizedException(INVALID_CREDENTIALS_MESSAGE);
          });

      TenantContext.setCurrentTenant(tenantId);
      final Authentication authentication = this.authenticationManager.authenticate(
          new UsernamePasswordAuthenticationToken(request.username(), request.password())
      );
      final AuthenticatedUser principal = extractPrincipal(authentication);
      log.debug("Login succeeded - userId: {}, tenant: {}", principal.id(), principal.tenantId());
      return issueTokens(principal);

    } catch (final AuthenticationException e) {

      log.warn("Login failed for company code: {}, username: {} - {}",
          request.companyCode(), request.username(), e.getMessage());
      throw new UnauthorizedException(INVALID_CREDENTIALS_MESSAGE, e);
    } finally {
      TenantContext.clear();
    }
  }

  @Override
  public LoginResponse refresh(final RefreshTokenRequest request) {

    final TokenClaims claims = this.tokenService.parseRefreshToken(request.refreshToken());

    if (claims.principalType() != TokenClaims.PrincipalType.TENANT_USER || claims.tenantId() == null) {
      throw new UnauthorizedException("Invalid refresh token");
    }


    TenantContext.setCurrentTenant(claims.tenantId());
    try {
      final AuthenticatedUser current = this.userDetailsService.loadUserById(claims.tenantId(), claims.userId());

      if (!current.enabled()) {
        log.warn("Refresh rejected - account disabled. userId: {}, tenant: {}", current.id(), current.tenantId());
        throw new UnauthorizedException("Account is disabled");
      }

      log.debug("Token refreshed - userId: {}, tenant: {}", current.id(), current.tenantId());
      return issueTokens(current);
    } finally {
      TenantContext.clear();
    }
  }

  private AuthenticatedUser extractPrincipal(final Authentication authentication) {

    if (!(authentication.getPrincipal() instanceof AuthenticatedUser principal)) {
      log.error("Unexpected principal type: {}", Objects.requireNonNull(authentication.getPrincipal()).getClass());
      throw new UnauthorizedException(INVALID_CREDENTIALS_MESSAGE);
    }
    return principal;
  }

  private LoginResponse issueTokens(final AuthenticatedUser user) {
    final Set<String> roles = user.roles().stream()
        .map(UserRole::name)
        .collect(Collectors.toUnmodifiableSet());
    final String accessToken = this.tokenService.generateAccessToken(user.id(), user.tenantId(), roles, TokenClaims.PrincipalType.TENANT_USER);
    final String refreshToken = this.tokenService.generateRefreshToken(user.id(), user.tenantId(), roles, TokenClaims.PrincipalType.TENANT_USER);
    return LoginResponse.bearer(accessToken, refreshToken, toUserSummary(user));
  }

  private UserSummary toUserSummary(final AuthenticatedUser user) {
    return new UserSummary(
        user.id(),
        user.tenantId(),
        user.username(),
        user.fullName(),
        user.roles().stream().map(UserRole::name).collect(Collectors.toSet())
    );
  }
}