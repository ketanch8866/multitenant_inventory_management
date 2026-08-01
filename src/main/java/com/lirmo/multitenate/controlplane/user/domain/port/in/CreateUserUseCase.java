package com.lirmo.multitenate.controlplane.user.domain.port.in;

import com.lirmo.multitenate.controlplane.user.domain.model.User;
import com.lirmo.multitenate.controlplane.user.domain.port.in.command.CreateUserCommand;

public interface CreateUserUseCase {
  User createUser(CreateUserCommand command);
}
