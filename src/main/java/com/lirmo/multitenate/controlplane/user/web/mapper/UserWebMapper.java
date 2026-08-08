package com.lirmo.multitenate.controlplane.user.web.mapper;

import com.lirmo.multitenate.controlplane.user.domain.model.User;
import com.lirmo.multitenate.controlplane.user.domain.port.in.command.ChangePasswordCommand;
import com.lirmo.multitenate.controlplane.user.domain.port.in.command.CreateUserCommand;
import com.lirmo.multitenate.controlplane.user.domain.port.in.command.UpdateUserCommand;
import com.lirmo.multitenate.controlplane.user.web.dto.ChangePasswordRequest;
import com.lirmo.multitenate.controlplane.user.web.dto.ChangePasswordResponse;
import com.lirmo.multitenate.controlplane.user.web.dto.CreateUserRequest;
import com.lirmo.multitenate.controlplane.user.web.dto.UpdateUserRequest;
import org.springframework.stereotype.Component;

@Component
public class UserWebMapper {

  public CreateUserCommand toCommand(final CreateUserRequest request, final String tenantId, final String createdBy) {
    return new CreateUserCommand(
        tenantId, request.username(), request.email(), request.password(),
        request.firstName(), request.lastName(), request.roles(), createdBy);
  }

  public UpdateUserCommand toCommand(final UpdateUserRequest request, final String tenantId, final String userId,
                                     final String updatedBy) {
    return new UpdateUserCommand(
        tenantId, userId, request.email(), request.firstName(), request.lastName(), request.roles(), updatedBy);
  }

  public ChangePasswordResponse toPasswordChangeResponse(final User user) {
    return new ChangePasswordResponse(user.getId(), "Password changed successfully.", user.getUpdatedAt());
  }

  public ChangePasswordCommand toCommand(final ChangePasswordRequest request, final String tenantId,
                                         final String userId, final String updatedBy, boolean requireCurrentPasswordCheck) {
    return new ChangePasswordCommand(
        tenantId,
        userId,
        request.currentPassword(),
        request.newPassword(),
        updatedBy,
        requireCurrentPasswordCheck);
  }
}
