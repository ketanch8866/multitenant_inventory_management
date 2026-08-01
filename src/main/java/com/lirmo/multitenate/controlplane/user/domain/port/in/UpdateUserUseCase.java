package com.lirmo.multitenate.controlplane.user.domain.port.in;

import com.lirmo.multitenate.controlplane.user.domain.model.User;
import com.lirmo.multitenate.controlplane.user.domain.port.in.command.UpdateUserCommand;

public interface UpdateUserUseCase {
  User updateUser(UpdateUserCommand command);
}