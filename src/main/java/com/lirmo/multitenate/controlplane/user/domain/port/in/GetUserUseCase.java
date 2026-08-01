package com.lirmo.multitenate.controlplane.user.domain.port.in;

import com.lirmo.multitenate.controlplane.user.domain.model.User;
import com.lirmo.multitenate.shared.models.PageResult;

public interface GetUserUseCase {
  User getUser(String tenantId, String userId);
  PageResult<User> listUsers(String tenantId, int page, int size);
}
