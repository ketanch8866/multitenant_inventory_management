package com.lirmo.multitenate.controlplane.platformuser.application.usecases;

import com.lirmo.multitenate.controlplane.platformuser.application.usecases.support.PlatformUserLookupHelper;
import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.CreatePlatformUserUseCase;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.command.CreatePlatformUserCommand;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.out.PlatformUserRepository;
import com.lirmo.multitenate.controlplane.user.domain.exception.UserDomainException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;

@RequiredArgsConstructor
@Service
@Slf4j
public class CreatePlatformUserService implements CreatePlatformUserUseCase {

  private final PlatformUserRepository userRepository;
  private final PasswordEncoder passwordEncoder;
  private final PlatformUserLookupHelper lookupHelper;

  @Override
  public PlatformUser createPlatformUser(final CreatePlatformUserCommand command) {
    final String username = this.lookupHelper.normalize(command.username());
    final String email = this.lookupHelper.normalize(command.email());

    if (this.userRepository.existsByUsernameAndDeletedFalse(username)) {
      throw UserDomainException.duplicateUsername(username);
    }
    if (this.userRepository.existsByEmailAndDeletedFalse(email)) {
      throw UserDomainException.duplicateEmail(email);
    }

    final PlatformUser user = PlatformUser.builder()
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

    final PlatformUser saved = this.userRepository.save(user);
    log.info("User created - userId: {}, role: {}", saved.getId(), saved.getRoles());
    return saved;
  }
}
