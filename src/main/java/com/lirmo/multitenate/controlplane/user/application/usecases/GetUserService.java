package com.lirmo.multitenate.controlplane.user.application.usecases;

import com.lirmo.multitenate.controlplane.user.application.usecases.support.UserLookupHelper;
import com.lirmo.multitenate.controlplane.user.domain.model.User;
import com.lirmo.multitenate.controlplane.user.domain.port.in.GetUserUseCase;
import com.lirmo.multitenate.controlplane.user.domain.port.out.UserRepository;
import com.lirmo.multitenate.shared.models.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class GetUserService implements GetUserUseCase {

  private final UserRepository userRepository;
  private final UserLookupHelper lookupHelper;

  @Override
  public User getUser(final String tenantId, final String userId) {
    return this.lookupHelper.requireActiveUser(tenantId, userId);
  }

  @Override
  public PageResult<User> listUsers(final String tenantId, final int page, final int size) {
    return this.userRepository.findAllByTenantId(tenantId, page, size);
  }
}