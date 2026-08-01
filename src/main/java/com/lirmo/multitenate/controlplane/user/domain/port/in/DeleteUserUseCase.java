package com.lirmo.multitenate.controlplane.user.domain.port.in;

public interface DeleteUserUseCase {
  void deleteUser(String tenantId, String userId, String deletedBy);
}
