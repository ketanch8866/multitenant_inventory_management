package com.lirmo.multitenate.controlplane.authentication.application.service;

import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;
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
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PlatformAuthenticationService {

  private static final String INVALID_CREDENTIALS_MESSAGE = "Invalid username or password";

  private final PlatformUserRepository repository;
  private final PasswordEncoder passwordEncoder;
  private final TokenService tokenService;

  public PlatformLoginResponse login(final PlatformLoginRequest request) {
    final PlatformUser user = this.repository.findByUsernameAndDeletedFalse(request.username())
        .orElseThrow(() -> {
          log.warn("Platform login failed - unknown username: {}", request.username());
          return new UnauthorizedException(INVALID_CREDENTIALS_MESSAGE);
        });

    if (!this.passwordEncoder.matches(request.password(), user.getPassword())) {
      log.warn("Platform login failed - bad password. username: {}", request.username());
      throw new UnauthorizedException(INVALID_CREDENTIALS_MESSAGE);
    }

    log.warn("Platform login succeeded - userId: {}, username: {}, roles: {}", // WARN — high-privilege auth event,
                                                                               // always audit-visible
        user.getId(), user.getUsername(), user.getRoles());
    return issueTokens(user);
  }

  public PlatformLoginResponse refresh(final RefreshTokenRequest request) {
    final TokenClaims claims = this.tokenService.parseClaims(request.refreshToken());
    if (claims.principalType() != TokenClaims.PrincipalType.PLATFORM_USER) {
      throw new UnauthorizedException("Not a platform refresh token");
    }
    final PlatformUser user = this.repository.findByIdAndDeletedFalse(claims.userId())
        .orElseThrow(() -> new UnauthorizedException("Platform user no longer exists"));
    return issueTokens(user);
  }

  private PlatformLoginResponse issueTokens(final PlatformUser user) {
    final Set<String> roleNames = user.getRoles().stream().map(Enum::name).collect(Collectors.toSet());
    final String accessToken = this.tokenService.generateAccessToken(
        user.getId(), "platform_tenant", roleNames, TokenClaims.PrincipalType.PLATFORM_USER);
    final String refreshToken = this.tokenService.generateRefreshToken(
        user.getId(), "platform_tenant", roleNames, TokenClaims.PrincipalType.PLATFORM_USER);
    return new PlatformLoginResponse(accessToken, refreshToken,
        new PlatformUserSummary(user.getId(), user.getUsername(), user.getFullName(), roleNames));
  }
}