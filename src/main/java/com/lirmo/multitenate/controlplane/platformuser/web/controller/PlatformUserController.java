package com.lirmo.multitenate.controlplane.platformuser.web.controller;

import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.*;
import com.lirmo.multitenate.controlplane.platformuser.web.dto.ChangePlatformUserPasswordRequest;
import com.lirmo.multitenate.controlplane.platformuser.web.dto.CreatePlatformUserRequest;
import com.lirmo.multitenate.controlplane.platformuser.web.dto.PlatformUserResponse;
import com.lirmo.multitenate.controlplane.platformuser.web.dto.UpdatePlatformUserRequest;
import com.lirmo.multitenate.controlplane.platformuser.web.mapper.PlatformUserWebMapper;
import com.lirmo.multitenate.shared.response.PagedResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/platform/users")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('ROLE_PLATFORM_ADMIN')")
public class PlatformUserController {


  private final UpdatePlatformUserUseCase updatePlatformUserUseCase;
  private final ChangePlatformUserPasswordUseCase changePasswordUseCase;
  private final GetPlatformUserUseCase getPlatformUserUseCase;
  private final DeletePlatformUserUseCase deletePlatformUserUseCase;
  private final CreatePlatformUserUseCase createPlatformUserUseCase;
  private final PlatformUserWebMapper mapper;


  @PostMapping
  public ResponseEntity<PlatformUserResponse> create(
      @Valid @RequestBody CreatePlatformUserRequest request,
      Authentication authentication) {

    PlatformUser created = createPlatformUserUseCase.createPlatformUser(
        mapper.toCommand(request, authentication.getName()));

    return ResponseEntity
        .created(URI.create("/api/v1/platform/users/" + created.getId()))
        .body(PlatformUserResponse.from(created));
  }

  @GetMapping("/{userId}")
  public ResponseEntity<PlatformUserResponse> get(@PathVariable String userId) {

    return ResponseEntity.ok(
        PlatformUserResponse.from(
            getPlatformUserUseCase.getUser(userId)
        )
    );
  }

  @GetMapping
  public ResponseEntity<PagedResponse<PlatformUserResponse>> list(
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {

    var result = getPlatformUserUseCase.listUsers(page, size);

    return ResponseEntity.ok(
        PagedResponse.from(result, PlatformUserResponse::from)
    );
  }

  @PutMapping("/{userId}")
  public ResponseEntity<PlatformUserResponse> update(
      @PathVariable String userId,
      @Valid @RequestBody UpdatePlatformUserRequest request,
      Authentication authentication) {

    PlatformUser updated =
        updatePlatformUserUseCase.updatePlatformUser(
            mapper.toCommand(
                request,
                userId,
                authentication.getName()));

    return ResponseEntity.ok(
        PlatformUserResponse.from(updated)
    );
  }

  @PatchMapping("/{userId}/password")
  public ResponseEntity<Void> changePassword(
      @PathVariable String userId,
      @Valid @RequestBody ChangePlatformUserPasswordRequest request,
      Authentication authentication) {

    boolean isSelf = userId.equals(authentication.getName());

    if (!isSelf) {
      throw new AccessDeniedException(
          "Platform users can only change their own password.");
    }

    changePasswordUseCase.changePassword(
        mapper.toCommand(
            request,
            userId,
            authentication.getName(),
            true));

    return ResponseEntity.noContent().build();
  }

  @DeleteMapping("/{userId}")
  public ResponseEntity<Void> delete(
      @PathVariable String userId,
      Authentication authentication) {

    deletePlatformUserUseCase.deleteUser(
        userId,
        authentication.getName());

    return ResponseEntity.noContent().build();
  }
}