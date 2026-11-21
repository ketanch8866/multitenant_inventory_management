package com.lirmo.multitenate.controlplane.user.application.usecases;

import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;
import com.lirmo.multitenate.controlplane.authentication.domain.port.in.RefreshTokenUseCase;
import com.lirmo.multitenate.controlplane.user.application.usecases.support.UserLookupHelper;
import com.lirmo.multitenate.controlplane.user.domain.exception.UserDomainException;
import com.lirmo.multitenate.controlplane.user.domain.model.User;
import com.lirmo.multitenate.controlplane.user.domain.port.in.ChangePasswordUseCase;
import com.lirmo.multitenate.controlplane.user.domain.port.in.command.ChangePasswordCommand;
import com.lirmo.multitenate.controlplane.user.domain.port.out.UserRepository;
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
public class ChangePasswordService implements ChangePasswordUseCase {

  private static final int MIN_PASSWORD_LENGTH = 8;

  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;
  private final UserLookupHelper lookupHelper;
  private final RefreshTokenUseCase refreshTokens;

  @Override
  public User changePassword(final ChangePasswordCommand command) {
    final User existing = this.lookupHelper.requireActiveUser(command.tenantId(), command.userId());

    if (command.selfService()) {
      if (command.currentRawPassword() == null || command.currentRawPassword().isBlank()) {
        throw UserDomainException.missingCurrentPassword();
      }
      if (!this.passwordEncoder.matches(command.currentRawPassword(), existing.getPassword())) {
        log.warn("Change-password rejected - current password mismatch. userId: {}, tenant: {}",
            command.userId(), command.tenantId());
        throw new UnauthorizedException("Current password is incorrect");
      }
    } else {
      log.warn("Admin-initiated password reset - targetUserId: {}, tenant: {}, resetBy: {}",
          command.userId(), command.tenantId(), command.updatedBy());
    }

    if (command.newRawPassword() == null || command.newRawPassword().isBlank()) {
      throw UserDomainException.blankPasswordHash();
    }
    if (command.newRawPassword().length() < MIN_PASSWORD_LENGTH) {
      throw UserDomainException.passwordTooShort(MIN_PASSWORD_LENGTH);
    }
    if (this.passwordEncoder.matches(command.newRawPassword(), existing.getPassword())) {
      throw UserDomainException.newPasswordSameAsCurrent();
    }

    final User updated = existing.toBuilder()
        .password(this.passwordEncoder.encode(command.newRawPassword()))
        .updatedAt(Instant.now())
        .updatedBy(command.updatedBy())
        .build();

    final User saved = this.userRepository.save(updated);
    this.refreshTokens.revokeSessionsOf(TokenClaims.PrincipalType.TENANT_USER, saved.getId());
    log.info("Password changed - userId: {}, tenant: {}, selfService: {}",
        saved.getId(), saved.getTenantId(), command.selfService());
    return saved;

  }

  private void validateNewPassword(
      final ChangePasswordCommand command,
      final User existing) {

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