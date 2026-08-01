package com.lirmo.multitenate.controlplane.user.web.controller;

import com.lirmo.multitenate.configuration.tenantConfig.TenantContext;
import com.lirmo.multitenate.controlplane.user.domain.model.User;
import com.lirmo.multitenate.controlplane.user.domain.model.UserRole;
import com.lirmo.multitenate.controlplane.user.domain.port.in.*;
import com.lirmo.multitenate.controlplane.user.web.dto.ChangePasswordRequest;
import com.lirmo.multitenate.controlplane.user.web.dto.CreateUserRequest;
import com.lirmo.multitenate.controlplane.user.web.dto.UpdateUserRequest;
import com.lirmo.multitenate.controlplane.user.web.dto.UserResponse;
import com.lirmo.multitenate.controlplane.user.web.mapper.UserWebMapper;
import com.lirmo.multitenate.shared.response.PagedResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

  private final CreateUserUseCase createUserUseCase;
  private final UpdateUserUseCase updateUserUseCase;
  private final ChangePasswordUseCase changePasswordUseCase;
  private final GetUserUseCase getUserUseCase;
  private final DeleteUserUseCase deleteUserUseCase;
  private final UserWebMapper mapper;

  @PostMapping
  @PreAuthorize("hasAuthority('ROLE_COMPANY_ADMIN') or hasAuthority('ROLE_PLATFORM_ADMIN')")
  public ResponseEntity<UserResponse> createUser(@Valid @RequestBody final CreateUserRequest request,
                                                 final Authentication authentication) {
    final User created = this.createUserUseCase.createUser(
        this.mapper.toCommand(request, TenantContext.getCurrentTenant(), authentication.getName()));
    return ResponseEntity.status(HttpStatus.CREATED).body(UserResponse.from(created));
  }

  @GetMapping("/{userId}")
  public ResponseEntity<UserResponse> getUser(@PathVariable final String userId) {
    final User user = this.getUserUseCase.getUser(TenantContext.getCurrentTenant(), userId);
    return ResponseEntity.ok(UserResponse.from(user));
  }

  @GetMapping
  public ResponseEntity<PagedResponse<UserResponse>> listUsers(
      @RequestParam(defaultValue = "0") final int page,
      @RequestParam(defaultValue = "20") final int size) {
    final var result = this.getUserUseCase.listUsers(TenantContext.getCurrentTenant(), page, size);
    return ResponseEntity.ok(PagedResponse.from(result, UserResponse::from));
  }

  @PutMapping("/{userId}")
  @PreAuthorize("hasAuthority('ROLE_COMPANY_ADMIN') or hasAuthority('ROLE_PLATFORM_ADMIN')")
  public ResponseEntity<UserResponse> updateUser(@PathVariable final String userId,
                                                 @Valid @RequestBody final UpdateUserRequest request,
                                                 final Authentication authentication) {
    final User updated = this.updateUserUseCase.updateUser(
        this.mapper.toCommand(request, TenantContext.getCurrentTenant(), userId, authentication.getName()));
    return ResponseEntity.ok(UserResponse.from(updated));
  }

  @PatchMapping("/{userId}/password")
  public ResponseEntity<Void> changePassword(@PathVariable final String userId,
                                             @Valid @RequestBody final ChangePasswordRequest request,
                                             final Authentication authentication) {
    final boolean isSelf = userId.equals(authentication.getName());
    final boolean isAdmin = authentication.getAuthorities().stream()
        .anyMatch(a -> a.getAuthority().equals(UserRole.ROLE_COMPANY_ADMIN.name())
        );

    if (!isSelf && !isAdmin) {
      throw new AccessDeniedException("You can only change your own password");
    }
    this.changePasswordUseCase.changePassword(
        this.mapper.toCommand(request, TenantContext.getCurrentTenant(), userId, authentication.getName(), isSelf));
    return ResponseEntity.noContent().build();
  }

  @DeleteMapping("/{userId}")
  @PreAuthorize("hasAuthority('ROLE_COMPANY_ADMIN') or hasAuthority('ROLE_PLATFORM_ADMIN')")
  public ResponseEntity<Void> deleteUser(@PathVariable final String userId, final Authentication authentication) {
    this.deleteUserUseCase.deleteUser(TenantContext.getCurrentTenant(), userId, authentication.getName());
    return ResponseEntity.noContent().build();
  }
}
