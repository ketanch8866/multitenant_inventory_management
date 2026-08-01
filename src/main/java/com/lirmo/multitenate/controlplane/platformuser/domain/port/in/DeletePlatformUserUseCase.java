package com.lirmo.multitenate.controlplane.platformuser.domain.port.in;

public interface DeletePlatformUserUseCase {
  void deleteUser(final String userId, final String deletedBy);
}
