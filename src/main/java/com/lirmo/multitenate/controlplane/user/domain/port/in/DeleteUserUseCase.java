package com.lirmo.multitenate.controlplane.user.domain.port.in;

import com.lirmo.multitenate.controlplane.user.domain.model.User;

public interface DeleteUserUseCase {
  User deleteUser(String tenantId, String userId, String deletedBy);
}
