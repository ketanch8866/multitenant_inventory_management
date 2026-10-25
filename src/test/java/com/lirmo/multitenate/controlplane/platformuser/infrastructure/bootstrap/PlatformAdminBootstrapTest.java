package com.lirmo.multitenate.controlplane.platformuser.infrastructure.bootstrap;

import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformRole;
import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.CreatePlatformUserUseCase;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.command.CreatePlatformUserCommand;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.out.PlatformUserRepository;
import com.lirmo.multitenate.controlplane.user.domain.exception.UserDomainException;
import com.lirmo.multitenate.shared.models.PageResult;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlatformAdminBootstrapTest {

  private static final String STRONG_PASSWORD = "a-very-strong-password";

  private final FakeUsers users = new FakeUsers();
  private final List<CreatePlatformUserCommand> created = new ArrayList<>();
  private final CreatePlatformUserUseCase recordingUseCase = command -> {
    this.created.add(command);
    this.users.total++;
    return administrator(command);
  };

  @Test
  void createsTheFirstAdministratorWhenNoneExistsAndTheEnvironmentProvidesOne() {
    bootstrap(this.recordingUseCase, "root", "root@example.test", STRONG_PASSWORD).run(null);

    assertEquals(1, this.created.size());
    final CreatePlatformUserCommand command = this.created.get(0);
    assertEquals("root", command.username());
    assertEquals("root@example.test", command.email());
    assertEquals(STRONG_PASSWORD, command.rawPassword());
    assertEquals(Set.of(PlatformRole.ROLE_PLATFORM_ADMIN), command.roles());
    assertEquals("system:bootstrap", command.createdBy());
  }

  @Test
  void doesNothingOnceAnyPlatformUserExists() {
    this.users.total = 1;

    bootstrap(this.recordingUseCase, "root", "root@example.test", STRONG_PASSWORD).run(null);

    assertTrue(this.created.isEmpty());
  }

  @Test
  void doesNotRunTwice() {
    final PlatformAdminBootstrap bootstrap = bootstrap(this.recordingUseCase, "root", "root@example.test", STRONG_PASSWORD);

    bootstrap.run(null);
    bootstrap.run(null);

    assertEquals(1, this.created.size());
  }

  @Test
  void createsNothingAndDoesNotFailWhenTheEnvironmentProvidesNoAccount() {
    bootstrap(this.recordingUseCase, "", "", "").run(null);

    assertTrue(this.created.isEmpty());
  }

  @Test
  void refusesAWeakBootstrapPassword() {
    final PlatformAdminBootstrap bootstrap = bootstrap(this.recordingUseCase, "root", "root@example.test", "short-pass");

    assertThrows(IllegalStateException.class, () -> bootstrap.run(null));
    assertTrue(this.created.isEmpty());
  }

  @Test
  void toleratesAnotherInstanceCreatingTheAdministratorFirst() {
    final CreatePlatformUserUseCase losingTheRace = command -> {
      this.users.total++;
      throw UserDomainException.duplicateUsername(command.username());
    };

    bootstrap(losingTheRace, "root", "root@example.test", STRONG_PASSWORD).run(null);

    assertEquals(1, this.users.total);
  }

  @Test
  void failsWhenCreationFailsAndStillNoAdministratorExists() {
    final CreatePlatformUserUseCase failing = command -> {
      throw UserDomainException.duplicateEmail(command.email());
    };
    final PlatformAdminBootstrap bootstrap = bootstrap(failing, "root", "root@example.test", STRONG_PASSWORD);

    assertThrows(UserDomainException.class, () -> bootstrap.run(null));
  }

  private PlatformAdminBootstrap bootstrap(final CreatePlatformUserUseCase useCase, final String username,
                                           final String email, final String password) {
    return new PlatformAdminBootstrap(this.users, useCase, username, email, password, "Platform", "Administrator");
  }

  private static PlatformUser administrator(final CreatePlatformUserCommand command) {
    return PlatformUser.builder()
        .id("platform-1")
        .username(command.username())
        .email(command.email())
        .password("{hash}")
        .roles(command.roles())
        .firstName(command.firstName())
        .lastName(command.lastName())
        .build();
  }

  /** Only {@code findAll} is expected to be used; every other call is a bug in the code under test. */
  private static final class FakeUsers implements PlatformUserRepository {

    private int total;

    @Override
    public PageResult<PlatformUser> findAll(final int page, final int size) {
      return new PageResult<>(List.of(), page, size, this.total, this.total == 0 ? 0 : 1);
    }

    @Override
    public boolean existsByUsernameAndDeletedFalse(final String username) {
      throw new UnsupportedOperationException();
    }

    @Override
    public boolean existsByEmailAndDeletedFalse(final String email) {
      throw new UnsupportedOperationException();
    }

    @Override
    public PlatformUser save(final PlatformUser user) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Optional<PlatformUser> findByIdAndDeletedFalse(final String id) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Optional<PlatformUser> findByUsernameAndDeletedFalse(final String username) {
      throw new UnsupportedOperationException();
    }
  }
}
