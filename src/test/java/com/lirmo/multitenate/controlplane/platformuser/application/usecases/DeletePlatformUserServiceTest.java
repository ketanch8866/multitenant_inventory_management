package com.lirmo.multitenate.controlplane.platformuser.application.usecases;

import com.lirmo.multitenate.controlplane.platformuser.application.usecases.support.PlatformUserLookupHelper;
import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformRole;
import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
import com.lirmo.multitenate.testsupport.InMemoryPlatformUsers;
import com.lirmo.multitenate.testsupport.RecordingRefreshTokens;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertThrows;

class DeletePlatformUserServiceTest {

  private final InMemoryPlatformUsers users = new InMemoryPlatformUsers(support());
  private final RecordingRefreshTokens refreshTokens = new RecordingRefreshTokens();
  private final DeletePlatformUserService service =
      new DeletePlatformUserService(this.users, new PlatformUserLookupHelper(this.users), this.refreshTokens);

  private static PlatformUser support() {
    return PlatformUser.builder()
        .id("support-1")
        .username("support")
        .email("support@example.test")
        .password("{hash}")
        .roles(Set.of(PlatformRole.ROLE_PLATFORM_ADMIN))
        .firstName("Support")
        .lastName("Agent")
        .build();
  }

  @Test
  void deletingAPlatformUserEndsEverySessionOfThatUser() {
    this.service.deleteUser("support-1", "root-1");

    assertTrue(this.users.get("support-1").isDeleted());
    assertEquals(List.of("PLATFORM_USER:support-1"), this.refreshTokens.revokedSessions);
  }

  @Test
  void deletingAnUnknownPlatformUserEndsNothing() {
    assertThrows(ResourceNotFoundException.class, () -> this.service.deleteUser("nobody", "root-1"));

    assertTrue(this.refreshTokens.revokedSessions.isEmpty());
  }
}
