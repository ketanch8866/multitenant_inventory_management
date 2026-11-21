package com.lirmo.multitenate.controlplane.user.application.usecases;

import com.lirmo.multitenate.controlplane.user.application.usecases.support.UserLookupHelper;
import com.lirmo.multitenate.controlplane.user.domain.model.User;
import com.lirmo.multitenate.controlplane.user.domain.model.UserRole;
import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
import com.lirmo.multitenate.testsupport.FakeUsers;
import com.lirmo.multitenate.testsupport.RecordingRefreshTokens;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeleteUserServiceTest {

  private final FakeUsers users = new FakeUsers(bob());
  private final RecordingRefreshTokens refreshTokens = new RecordingRefreshTokens();
  private final DeleteUserService service =
      new DeleteUserService(this.users, new UserLookupHelper(this.users), this.refreshTokens);

  private static User bob() {
    return User.builder()
        .id("user-2")
        .tenantId("tenant-1")
        .email("bob@example.test")
        .username("bob")
        .password("{hash}")
        .roles(Set.of(UserRole.ROLE_USER))
        .firstName("Bob")
        .lastName("Example")
        .deleted(false)
        .build();
  }

  @Test
  void deletingAUserEndsEverySessionOfThatUser() {
    final User deleted = this.service.deleteUser("tenant-1", "user-2", "admin-1");

    assertTrue(deleted.getDeleted());
    assertEquals(List.of("TENANT_USER:user-2"), this.refreshTokens.revokedSessions);
  }

  @Test
  void deletingAnUnknownUserEndsNothing() {
    assertThrows(ResourceNotFoundException.class, () -> this.service.deleteUser("tenant-1", "nobody", "admin-1"));

    assertTrue(this.refreshTokens.revokedSessions.isEmpty());
  }
}
