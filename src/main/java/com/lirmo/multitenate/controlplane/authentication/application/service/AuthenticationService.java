package com.lirmo.multitenate.controlplane.authentication.application.service;


import com.lirmo.multitenate.configuration.tenantConfig.TenantContext;
import com.lirmo.multitenate.controlplane.authentication.domain.models.ClientContext;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshPrincipal;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRotation;
import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;
import com.lirmo.multitenate.controlplane.authentication.domain.port.in.AuthenticationUseCase;
import com.lirmo.multitenate.controlplane.authentication.domain.port.in.RefreshTokenUseCase;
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
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthenticationService implements AuthenticationUseCase {

  private static final String INVALID_CREDENTIALS_MESSAGE = "Invalid username or password or company code";
  private static final String INVALID_REFRESH_TOKEN_MESSAGE = "Invalid refresh token";

  private final AuthenticationManager authenticationManager;
  private final TokenService tokenService;
  private final CustomUserDetailsService userDetailsService;
  private final TenantLookupPort tenantLookupPort;
  private final RefreshTokenUseCase refreshTokens;

  @Override
  public LoginResponse login(final LoginRequest request, final ClientContext client) {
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
      final String refreshToken = this.refreshTokens.issue(
          new RefreshPrincipal.OfTenantUser(principal.id(), principal.tenantId()), client);
      return issueTokens(principal, refreshToken);

    } catch (final AuthenticationException e) {

      log.warn("Login failed for company code: {}, username: {} - {}",
          request.companyCode(), request.username(), e.getMessage());
      throw new UnauthorizedException(INVALID_CREDENTIALS_MESSAGE, e);
    } finally {
      TenantContext.clear();
    }
  }

  @Override
  public LoginResponse refresh(final RefreshTokenRequest request, final ClientContext client) {
    final RefreshTokenRotation rotation = this.refreshTokens.rotate(
        request.refreshToken(), TokenClaims.PrincipalType.TENANT_USER, client);

    return switch (rotation) {
      case RefreshTokenRotation.Rejected rejected -> throw refused(rejected);
      case RefreshTokenRotation.Rotated rotated -> reissueFor(rotated);
    };
  }

  @Override
  public void logout(final RefreshTokenRequest request) {
    this.refreshTokens.logout(request.refreshToken(), TokenClaims.PrincipalType.TENANT_USER);
  }

  @Override
  public void logoutEverywhere(final String userId) {
    this.refreshTokens.revokeSessionsOf(TokenClaims.PrincipalType.TENANT_USER, userId);
  }

  private UnauthorizedException refused(final RefreshTokenRotation.Rejected rejected) {
    log.warn("Refresh refused - reason: {}", rejected.reason());
    return new UnauthorizedException(INVALID_REFRESH_TOKEN_MESSAGE);
  }

  private LoginResponse reissueFor(final RefreshTokenRotation.Rotated rotated) {
    if (!(rotated.principal() instanceof RefreshPrincipal.OfTenantUser tenantUser)) {
      throw sessionEnded(rotated.familyId(), "token does not belong to a tenant user");
    }
    if (!this.tenantLookupPort.isActive(tenantUser.tenantId())) {
      throw sessionEnded(rotated.familyId(), "tenant is not active");
    }
    TenantContext.setCurrentTenant(tenantUser.tenantId());
    try {
      final AuthenticatedUser current = loadCurrentUser(tenantUser, rotated.familyId());
      return issueTokens(current, rotated.newRawToken());
    } finally {
      TenantContext.clear();
    }
  }

  private AuthenticatedUser loadCurrentUser(final RefreshPrincipal.OfTenantUser tenantUser, final UUID familyId) {
    final AuthenticatedUser current;
    try {
      current = this.userDetailsService.loadUserById(tenantUser.tenantId(), tenantUser.id());
    } catch (final UsernameNotFoundException e) {
      throw sessionEnded(familyId, "user no longer exists");
    }
    if (!current.enabled()) {
      throw sessionEnded(familyId, "account is disabled");
    }
    return current;
  }

  /**
   * The exchange already happened, so the session has to be ended explicitly or its fresh successor would live on.
   */
  private UnauthorizedException sessionEnded(final UUID familyId, final String reason) {
    this.refreshTokens.revokeFamily(familyId);
    log.warn("Refresh refused and session revoked - {}", reason);
    return new UnauthorizedException(INVALID_REFRESH_TOKEN_MESSAGE);
  }

  private AuthenticatedUser extractPrincipal(final Authentication authentication) {

    if (!(authentication.getPrincipal() instanceof AuthenticatedUser principal)) {
      log.error("Unexpected principal type: {}", Objects.requireNonNull(authentication.getPrincipal()).getClass());
      throw new UnauthorizedException(INVALID_CREDENTIALS_MESSAGE);
    }
    return principal;
  }

  private LoginResponse issueTokens(final AuthenticatedUser user, final String refreshToken) {
    final Set<String> roles = user.roles().stream()
        .map(UserRole::name)
        .collect(Collectors.toUnmodifiableSet());
    final String accessToken = this.tokenService.generateAccessToken(
        user.id(), user.tenantId(), roles, TokenClaims.PrincipalType.TENANT_USER);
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
