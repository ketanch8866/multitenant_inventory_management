package com.lirmo.multitenate.controlplane.platformuser.application.usecases;


import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;
import com.lirmo.multitenate.controlplane.authentication.domain.port.in.RefreshTokenUseCase;
import com.lirmo.multitenate.controlplane.platformuser.application.usecases.support.PlatformUserLookupHelper;
import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.ChangePlatformUserPasswordUseCase;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.command.ChangePlatformUserPasswordCommand;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.out.PlatformUserRepository;
import com.lirmo.multitenate.controlplane.user.domain.exception.UserDomainException;
import com.lirmo.multitenate.shared.exception.UnauthorizedException;
import com.lirmo.multitenate.shared.transaction.ControlPlaneTransactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
@ControlPlaneTransactional
public class ChangePlatformUserPasswordService implements ChangePlatformUserPasswordUseCase {

  private static final int MIN_PASSWORD_LENGTH = 8;

  private final PlatformUserRepository userRepository;
  private final PasswordEncoder passwordEncoder;
  private final PlatformUserLookupHelper lookupHelper;
  private final RefreshTokenUseCase refreshTokens;

  @Override
  public void changePassword(final ChangePlatformUserPasswordCommand command) {

    final PlatformUser existing = lookupHelper.requireActiveUser(command.userId());

    if (command.selfService()) {

      if (!passwordEncoder.matches(
          command.currentRawPassword(),
          existing.getPassword())) {

        log.warn(
            "Change-password rejected - current password mismatch. userId: {}",
            command.userId()
        );

        throw new UnauthorizedException("Current password is incorrect");
      }
    }

    validateNewPassword(command, existing);

    final PlatformUser updated = existing.toBuilder()
        .password(passwordEncoder.encode(command.newRawPassword()))
        .updatedAt(Instant.now())
        .updatedBy(command.updatedBy())
        .build();

    userRepository.save(updated);
    refreshTokens.revokeSessionsOf(TokenClaims.PrincipalType.PLATFORM_USER, updated.getId());

    log.info(
        "Password changed - userId: {}",
        updated.getId());
  }

  private void validateNewPassword(
      final ChangePlatformUserPasswordCommand command,
      final PlatformUser existing) {

    if (command.newRawPassword() == null
        || command.newRawPassword().isBlank()) {
      throw UserDomainException.blankPasswordHash();
    }

    if (command.newRawPassword().length() < MIN_PASSWORD_LENGTH) {
      throw UserDomainException.passwordTooShort(MIN_PASSWORD_LENGTH);
    }

    if (passwordEncoder.matches(
        command.newRawPassword(),
        existing.getPassword())) {

      throw UserDomainException.newPasswordSameAsCurrent();
    }
  }
}