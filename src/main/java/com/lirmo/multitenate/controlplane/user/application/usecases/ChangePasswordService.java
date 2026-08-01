package com.lirmo.multitenate.controlplane.user.application.usecases;

import com.lirmo.multitenate.controlplane.user.application.usecases.support.UserLookupHelper;
import com.lirmo.multitenate.controlplane.user.domain.exception.UserDomainException;
import com.lirmo.multitenate.controlplane.user.domain.model.User;
import com.lirmo.multitenate.controlplane.user.domain.port.in.ChangePasswordUseCase;
import com.lirmo.multitenate.controlplane.user.domain.port.in.command.ChangePasswordCommand;
import com.lirmo.multitenate.controlplane.user.domain.port.out.UserRepository;
import com.lirmo.multitenate.shared.exception.UnauthorizedException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class ChangePasswordService implements ChangePasswordUseCase {

  private static final int MIN_PASSWORD_LENGTH = 8;

  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;
  private final UserLookupHelper lookupHelper;

  @Override
  public void changePassword(final ChangePasswordCommand command) {

    final User existing = lookupHelper.requireActiveUser(command.tenantId(), command.userId());

    if (command.selfService()) {

      if (!passwordEncoder.matches(
          command.currentRawPassword(),
          existing.getPassword())) {

        log.warn(
            "Change-password rejected - current password mismatch. userId: {}, tenant: {}",
            command.userId(),
            command.tenantId());

        throw new UnauthorizedException("Current password is incorrect");
      }
    }

    validateNewPassword(command, existing);

    final User updated = existing.toBuilder()
        .password(passwordEncoder.encode(command.newRawPassword()))
        .updatedAt(Instant.now())
        .updatedBy(command.updatedBy())
        .build();

    userRepository.save(updated);

    log.info(
        "Password changed - userId: {}, tenant: {}",
        updated.getId(),
        updated.getTenantId());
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