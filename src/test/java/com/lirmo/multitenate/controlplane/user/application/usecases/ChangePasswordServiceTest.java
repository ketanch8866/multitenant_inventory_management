package com.lirmo.multitenate.controlplane.user.application.usecases;

import com.lirmo.multitenate.controlplane.user.application.usecases.support.UserLookupHelper;
import com.lirmo.multitenate.controlplane.user.domain.model.User;
import com.lirmo.multitenate.controlplane.user.domain.model.UserRole;
import com.lirmo.multitenate.controlplane.user.domain.port.in.command.ChangePasswordCommand;
import com.lirmo.multitenate.shared.exception.UnauthorizedException;
import com.lirmo.multitenate.testsupport.FakeUsers;
import com.lirmo.multitenate.testsupport.RecordingRefreshTokens;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChangePasswordServiceTest {

  private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
  private final FakeUsers users = new FakeUsers(alice(this.encoder));
  private final ChangePasswordService service = new ChangePasswordService(
      this.users, this.encoder, new UserLookupHelper(this.users), this.refreshTokens);
  private final RecordingRefreshTokens refreshTokens = new RecordingRefreshTokens();

  private static User alice(final PasswordEncoder encoder) {
    return User.builder()
        .id("user-1")
        .tenantId("tenant-1")
        .email("alice@example.test")
        .username("alice")
        .password(encoder.encode("old-password"))
        .roles(Set.of(UserRole.ROLE_USER))
        .firstName("Alice")
        .lastName("Example")
        .deleted(false)
        .build();
  }

  @Test
  void changingAPasswordEndsEverySessionOfThatUser() {
    this.service.changePassword(
        new ChangePasswordCommand("tenant-1", "user-1", "old-password", "new-password-1", "user-1", true));

    assertTrue(this.encoder.matches("new-password-1", this.users.get("user-1").getPassword()));
    assertEquals(List.of("TENANT_USER:user-1"), this.refreshTokens.revokedSessions);
  }

  @Test
  void aRejectedPasswordChangeEndsNothing() {
    assertThrows(UnauthorizedException.class, () -> this.service.changePassword(
        new ChangePasswordCommand("tenant-1", "user-1", "wrong-password", "new-password-1", "user-1", true)));

    assertTrue(this.refreshTokens.revokedSessions.isEmpty());
  }
}
