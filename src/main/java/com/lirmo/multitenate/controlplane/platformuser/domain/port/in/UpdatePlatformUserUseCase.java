package com.lirmo.multitenate.controlplane.platformuser.domain.port.in;

import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.command.UpdatePlatformUserCommand;

public interface UpdatePlatformUserUseCase {
  PlatformUser  updatePlatformUser(UpdatePlatformUserCommand command);
}
