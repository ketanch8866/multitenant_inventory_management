package com.lirmo.multitenate.controlplane.platformuser.domain.port.in;


import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.command.ChangePlatformUserPasswordCommand;

public interface ChangePlatformUserPasswordUseCase {
  void changePassword(ChangePlatformUserPasswordCommand command);
}
