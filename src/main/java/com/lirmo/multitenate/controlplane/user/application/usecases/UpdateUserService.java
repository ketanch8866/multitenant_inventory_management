package com.lirmo.multitenate.controlplane.user.application.usecases;


import com.lirmo.multitenate.controlplane.user.application.usecases.support.UserLookupHelper;
import com.lirmo.multitenate.controlplane.user.domain.exception.UserDomainException;
import com.lirmo.multitenate.controlplane.user.domain.model.User;
import com.lirmo.multitenate.controlplane.user.domain.port.in.UpdateUserUseCase;
import com.lirmo.multitenate.controlplane.user.domain.port.in.command.UpdateUserCommand;
import com.lirmo.multitenate.controlplane.user.domain.port.out.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
public class UpdateUserService implements UpdateUserUseCase {

  private final UserRepository userRepository;
  private final UserLookupHelper lookupHelper;

  @Override
  public User updateUser(final UpdateUserCommand command) {
    final User existing = this.lookupHelper.requireActiveUser(command.tenantId(), command.userId());
    final String email = this.lookupHelper.normalize(command.email());

    if (!email.equals(existing.getEmail())
        && this.userRepository.existsByTenantIdAndEmailAndDeletedFalse(command.tenantId(), email)) {
      throw UserDomainException.duplicateEmail(email);
    }

    final User updated = existing.toBuilder()
        .email(email)
        .firstName(command.firstName())
        .lastName(command.lastName())
        .roles(command.roles())
        .updatedAt(Instant.now())
        .updatedBy(command.updatedBy())
        .build();

    updated.validate();

    final User saved = this.userRepository.save(updated);
    log.info("User updated - userId: {}, tenant: {}", saved.getId(), saved.getTenantId());
    return saved;
  }
}