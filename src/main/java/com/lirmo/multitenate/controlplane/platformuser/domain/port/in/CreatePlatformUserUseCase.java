package com.lirmo.multitenate.controlplane.platformuser.domain.port.in;

import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.command.CreatePlatformUserCommand;

public interface CreatePlatformUserUseCase {
    PlatformUser createPlatformUser(CreatePlatformUserCommand command);
}
