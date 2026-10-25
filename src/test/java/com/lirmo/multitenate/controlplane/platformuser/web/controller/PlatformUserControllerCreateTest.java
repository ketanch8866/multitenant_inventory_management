package com.lirmo.multitenate.controlplane.platformuser.web.controller;

import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformRole;
import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.CreatePlatformUserUseCase;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.command.CreatePlatformUserCommand;
import com.lirmo.multitenate.controlplane.platformuser.web.dto.CreatePlatformUserRequest;
import com.lirmo.multitenate.controlplane.platformuser.web.dto.PlatformUserResponse;
import com.lirmo.multitenate.controlplane.platformuser.web.mapper.PlatformUserWebMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;

import java.net.URI;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlatformUserControllerCreateTest {

  @Test
  void createsThePlatformUserOnBehalfOfTheAuthenticatedAdministrator() {
    final AtomicReference<CreatePlatformUserCommand> received = new AtomicReference<>();
    final CreatePlatformUserUseCase useCase = command -> {
      received.set(command);
      return PlatformUser.builder()
          .id("new-1")
          .username(command.username())
          .email(command.email())
          .password("{hash}")
          .roles(command.roles())
          .firstName(command.firstName())
          .lastName(command.lastName())
          .build();
    };
    final PlatformUserController controller =
        new PlatformUserController(null, null, null, null, useCase, new PlatformUserWebMapper());
    final Authentication administrator = new UsernamePasswordAuthenticationToken("root-1", null, List.of());

    final ResponseEntity<PlatformUserResponse> response = controller.create(
        new CreatePlatformUserRequest(
            "ops", "ops@example.test", "a-long-password", "Ops", "User", Set.of(PlatformRole.ROLE_PLATFORM_ADMIN)),
        administrator);

    assertEquals(201, response.getStatusCode().value());
    assertEquals(URI.create("/api/v1/platform/users/new-1"), response.getHeaders().getLocation());
    assertEquals("ops", response.getBody().username());
    assertEquals("root-1", received.get().createdBy());
    assertEquals("ops@example.test", received.get().email());
  }

  @Test
  void theWholeControllerIsRestrictedToPlatformAdministrators() {
    assertEquals("hasAuthority('ROLE_PLATFORM_ADMIN')",
        PlatformUserController.class.getAnnotation(PreAuthorize.class).value());
  }
}
