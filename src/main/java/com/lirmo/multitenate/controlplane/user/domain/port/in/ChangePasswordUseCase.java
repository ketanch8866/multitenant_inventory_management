package com.lirmo.multitenate.controlplane.user.domain.port.in;

import com.lirmo.multitenate.controlplane.user.domain.port.in.command.ChangePasswordCommand;

public interface ChangePasswordUseCase {
  void changePassword(ChangePasswordCommand command);
}
