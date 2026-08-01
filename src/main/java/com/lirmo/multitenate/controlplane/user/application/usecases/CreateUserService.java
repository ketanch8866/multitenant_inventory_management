package com.lirmo.multitenate.controlplane.user.application.usecases;


import com.lirmo.multitenate.controlplane.user.application.usecases.support.UserLookupHelper;
import com.lirmo.multitenate.controlplane.user.domain.exception.UserDomainException;
import com.lirmo.multitenate.controlplane.user.domain.model.User;
import com.lirmo.multitenate.controlplane.user.domain.port.in.CreateUserUseCase;
import com.lirmo.multitenate.controlplane.user.domain.port.in.command.CreateUserCommand;
import com.lirmo.multitenate.controlplane.user.domain.port.out.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
public class CreateUserService implements CreateUserUseCase {

  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;
  private final UserLookupHelper lookupHelper;

  @Override
  public User createUser(final CreateUserCommand command) {
    final String username = this.lookupHelper.normalize(command.username());
    final String email = this.lookupHelper.normalize(command.email());

    if (this.userRepository.existsByTenantIdAndUsernameAndDeletedFalse(command.tenantId(), username)) {
      throw UserDomainException.duplicateUsername(username);
    }
    if (this.userRepository.existsByTenantIdAndEmailAndDeletedFalse(command.tenantId(), email)) {
      throw UserDomainException.duplicateEmail(email);
    }

    final User user = User.builder()

        .tenantId(command.tenantId())
        .username(username)
        .email(email)
        .password(this.passwordEncoder.encode(command.rawPassword()))
        .roles(command.roles())
        .firstName(command.firstName())
        .lastName(command.lastName())
        .createdAt(Instant.now())
        .createdBy(command.createdBy())
        .deleted(false)
        .build();

    user.validate();

    final User saved = this.userRepository.save(user);
    log.info("User created - userId: {}, tenant: {}, role: {}", saved.getId(), saved.getTenantId(), saved.getRoles());
    return saved;
  }
}