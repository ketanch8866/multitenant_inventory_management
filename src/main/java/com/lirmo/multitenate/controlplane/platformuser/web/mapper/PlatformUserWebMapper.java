package com.lirmo.multitenate.controlplane.platformuser.web.mapper;

import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.command.ChangePlatformUserPasswordCommand;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.command.CreatePlatformUserCommand;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.command.UpdatePlatformUserCommand;
import com.lirmo.multitenate.controlplane.platformuser.web.dto.ChangePlatformUserPasswordRequest;
import com.lirmo.multitenate.controlplane.platformuser.web.dto.CreatePlatformUserRequest;
import com.lirmo.multitenate.controlplane.platformuser.web.dto.UpdatePlatformUserRequest;
import org.springframework.stereotype.Component;

@Component
public class PlatformUserWebMapper {

  public CreatePlatformUserCommand toCommand(final CreatePlatformUserRequest request, final String createdBy) {
    return new CreatePlatformUserCommand(
        request.username(), request.email(), request.password(),
        request.firstName(), request.lastName(), request.roles(), createdBy);
  }

  public UpdatePlatformUserCommand toCommand(final UpdatePlatformUserRequest request, final String userId,
                                             final String updatedBy) {
    return new UpdatePlatformUserCommand(
         userId, request.email(), request.firstName(), request.lastName(), request.roles(), updatedBy);
  }

  public ChangePlatformUserPasswordCommand toCommand(final ChangePlatformUserPasswordRequest request,
                                                     final String userId,
                                                     final String updatedBy,
                                                     boolean requireCurrentPasswordCheck) {
    return new ChangePlatformUserPasswordCommand(
        userId,
        request.currentPassword(),
        request.newPassword(),
        updatedBy,
        requireCurrentPasswordCheck);
  }
}
