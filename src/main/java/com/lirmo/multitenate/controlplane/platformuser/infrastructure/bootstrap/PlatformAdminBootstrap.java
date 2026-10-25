package com.lirmo.multitenate.controlplane.platformuser.infrastructure.bootstrap;

import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformRole;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.CreatePlatformUserUseCase;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.command.CreatePlatformUserCommand;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.out.PlatformUserRepository;
import com.lirmo.multitenate.shared.exception.DomainException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * The only way to get the first platform administrator. Registration used to be a public HTTP endpoint, which let
 * anyone create one; now the operator supplies the account through the environment and it is created at startup,
 * once, and only while no platform user exists.
 */
@Component
@Slf4j
public class PlatformAdminBootstrap implements ApplicationRunner {

  private static final int MIN_PASSWORD_LENGTH = 12;
  private static final String CREATED_BY = "system:bootstrap";

  private final PlatformUserRepository users;
  private final CreatePlatformUserUseCase createPlatformUser;
  private final String username;
  private final String email;
  private final String password;
  private final String firstName;
  private final String lastName;

  public PlatformAdminBootstrap(
      final PlatformUserRepository users,
      final CreatePlatformUserUseCase createPlatformUser,
      @Value("${PLATFORM_BOOTSTRAP_USERNAME:}") final String username,
      @Value("${PLATFORM_BOOTSTRAP_EMAIL:}") final String email,
      @Value("${PLATFORM_BOOTSTRAP_PASSWORD:}") final String password,
      @Value("${PLATFORM_BOOTSTRAP_FIRST_NAME:Platform}") final String firstName,
      @Value("${PLATFORM_BOOTSTRAP_LAST_NAME:Administrator}") final String lastName) {
    this.users = users;
    this.createPlatformUser = createPlatformUser;
    this.username = username;
    this.email = email;
    this.password = password;
    this.firstName = firstName;
    this.lastName = lastName;
  }

  @Override
  public void run(final ApplicationArguments args) {
    if (anyPlatformUserExists()) {
      return;
    }
    if (this.username.isBlank() || this.email.isBlank() || this.password.isBlank()) {
      log.warn("No platform administrator exists and PLATFORM_BOOTSTRAP_USERNAME / _EMAIL / _PASSWORD are not set: "
          + "nobody can manage tenants until one is created");
      return;
    }
    if (this.password.length() < MIN_PASSWORD_LENGTH) {
      throw new IllegalStateException(
          "PLATFORM_BOOTSTRAP_PASSWORD must be at least %d characters long".formatted(MIN_PASSWORD_LENGTH));
    }
    createFirstAdministrator();
  }

  private void createFirstAdministrator() {
    try {
      this.createPlatformUser.createPlatformUser(new CreatePlatformUserCommand(
          this.username, this.email, this.password, this.firstName, this.lastName,
          Set.of(PlatformRole.ROLE_PLATFORM_ADMIN), CREATED_BY));
      log.info("First platform administrator created from PLATFORM_BOOTSTRAP_*; remove the password from the environment");
    } catch (final DomainException | DataIntegrityViolationException e) {
      // Several instances can start together and all see an empty table; the losers must not fail their startup.
      if (!anyPlatformUserExists()) {
        throw e;
      }
      log.info("Platform administrator was created concurrently by another instance");
    }
  }

  private boolean anyPlatformUserExists() {
    return this.users.findAll(0, 1).totalElements() > 0;
  }
}
