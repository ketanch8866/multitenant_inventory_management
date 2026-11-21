package com.lirmo.multitenate.controlplane.platformuser.application.usecases;

import com.lirmo.multitenate.controlplane.platformuser.application.usecases.support.PlatformUserLookupHelper;
import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformRole;
import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.command.ChangePlatformUserPasswordCommand;
import com.lirmo.multitenate.shared.exception.UnauthorizedException;
import com.lirmo.multitenate.testsupport.InMemoryPlatformUsers;
import com.lirmo.multitenate.testsupport.RecordingRefreshTokens;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChangePlatformUserPasswordServiceTest {

  private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
  private final InMemoryPlatformUsers users = new InMemoryPlatformUsers(root(this.encoder));
  private final ChangePlatformUserPasswordService service = new ChangePlatformUserPasswordService(
      this.users, this.encoder, new PlatformUserLookupHelper(this.users), this.refreshTokens);
  private final RecordingRefreshTokens refreshTokens = new RecordingRefreshTokens();

  private static PlatformUser root(final PasswordEncoder encoder) {
    return PlatformUser.builder()
        .id("root-1")
        .username("root")
        .email("root@example.test")
        .password(encoder.encode("old-password"))
        .roles(Set.of(PlatformRole.ROLE_PLATFORM_ADMIN))
        .firstName("Root")
        .lastName("Admin")
        .build();
  }

  @Test
  void changingAPasswordEndsEverySessionOfThatPlatformUser() {
    this.service.changePassword(
        new ChangePlatformUserPasswordCommand("root-1", "old-password", "new-password-1", "root-1", true));

    assertTrue(this.encoder.matches("new-password-1", this.users.get("root-1").getPassword()));
    assertEquals(List.of("PLATFORM_USER:root-1"), this.refreshTokens.revokedSessions);
  }

  @Test
  void aRejectedPasswordChangeEndsNothing() {
    assertThrows(UnauthorizedException.class, () -> this.service.changePassword(
        new ChangePlatformUserPasswordCommand("root-1", "wrong-password", "new-password-1", "root-1", true)));

    assertTrue(this.refreshTokens.revokedSessions.isEmpty());
  }
}
