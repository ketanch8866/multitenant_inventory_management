package com.lirmo.multitenate.controlplane.authentication.application.service;

import com.lirmo.multitenate.controlplane.authentication.domain.models.ClientContext;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshPrincipal;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRotation;
import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;
import com.lirmo.multitenate.controlplane.authentication.domain.port.in.RefreshTokenUseCase;
import com.lirmo.multitenate.controlplane.authentication.domain.port.in.TokenService;
import com.lirmo.multitenate.controlplane.authentication.web.dto.PlatformLoginRequest;
import com.lirmo.multitenate.controlplane.authentication.web.dto.PlatformLoginResponse;
import com.lirmo.multitenate.controlplane.authentication.web.dto.PlatformUserSummary;
import com.lirmo.multitenate.controlplane.authentication.web.dto.RefreshTokenRequest;
import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.out.PlatformUserRepository;
import com.lirmo.multitenate.shared.exception.UnauthorizedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PlatformAuthenticationService {

  private static final String INVALID_CREDENTIALS_MESSAGE = "Invalid username or password";
  private static final String INVALID_REFRESH_TOKEN_MESSAGE = "Invalid refresh token";
  private static final String PLATFORM_TENANT = "platform_tenant";

  private final PlatformUserRepository repository;
  private final PasswordEncoder passwordEncoder;
  private final TokenService tokenService;
  private final RefreshTokenUseCase refreshTokens;

  public PlatformLoginResponse login(final PlatformLoginRequest request, final ClientContext client) {
    final PlatformUser user = this.repository.findByUsernameAndDeletedFalse(request.username())
        .orElseThrow(() -> {
          log.warn("Platform login failed - unknown username: {}", request.username());
          return new UnauthorizedException(INVALID_CREDENTIALS_MESSAGE);
        });

    if (!this.passwordEncoder.matches(request.password(), user.getPassword())) {
      log.warn("Platform login failed - bad password. username: {}", request.username());
      throw new UnauthorizedException(INVALID_CREDENTIALS_MESSAGE);
    }

    // WARN on purpose: a platform login is a high-privilege event that must always be visible.
    log.warn("Platform login succeeded - userId: {}, username: {}, roles: {}",
        user.getId(), user.getUsername(), user.getRoles());
    final String refreshToken = this.refreshTokens.issue(new RefreshPrincipal.OfPlatformUser(user.getId()), client);
    return issueTokens(user, refreshToken);
  }

  public PlatformLoginResponse refresh(final RefreshTokenRequest request, final ClientContext client) {
    final RefreshTokenRotation rotation = this.refreshTokens.rotate(
        request.refreshToken(), TokenClaims.PrincipalType.PLATFORM_USER, client);

    return switch (rotation) {
      case RefreshTokenRotation.Rejected rejected -> throw refused(rejected);
      case RefreshTokenRotation.Rotated rotated -> reissueFor(rotated);
    };
  }

  public void logout(final RefreshTokenRequest request) {
    this.refreshTokens.logout(request.refreshToken(), TokenClaims.PrincipalType.PLATFORM_USER);
  }

  public void logoutEverywhere(final String userId) {
    this.refreshTokens.revokeSessionsOf(TokenClaims.PrincipalType.PLATFORM_USER, userId);
  }

  private UnauthorizedException refused(final RefreshTokenRotation.Rejected rejected) {
    log.warn("Platform refresh refused - reason: {}", rejected.reason());
    return new UnauthorizedException(INVALID_REFRESH_TOKEN_MESSAGE);
  }

  private PlatformLoginResponse reissueFor(final RefreshTokenRotation.Rotated rotated) {
    final PlatformUser user = this.repository.findByIdAndDeletedFalse(rotated.principal().id())
        .orElseThrow(() -> sessionEnded(rotated.familyId(), "platform user no longer exists"));
    return issueTokens(user, rotated.newRawToken());
  }

  /**
   * The exchange already happened, so the session has to be ended explicitly or its fresh successor would live on.
   */
  private UnauthorizedException sessionEnded(final UUID familyId, final String reason) {
    this.refreshTokens.revokeFamily(familyId);
    log.warn("Platform refresh refused and session revoked - {}", reason);
    return new UnauthorizedException(INVALID_REFRESH_TOKEN_MESSAGE);
  }

  private PlatformLoginResponse issueTokens(final PlatformUser user, final String refreshToken) {
    final Set<String> roleNames = user.getRoles().stream().map(Enum::name).collect(Collectors.toSet());
    final String accessToken = this.tokenService.generateAccessToken(
        user.getId(), PLATFORM_TENANT, roleNames, TokenClaims.PrincipalType.PLATFORM_USER);
    return new PlatformLoginResponse(accessToken, refreshToken,
        new PlatformUserSummary(user.getId(), user.getUsername(), user.getFullName(), roleNames));
  }
}
