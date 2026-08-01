package com.lirmo.multitenate.controlplane.platformuser.application.usecases;

import com.lirmo.multitenate.controlplane.platformuser.application.usecases.support.PlatformUserLookupHelper;
import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.GetPlatformUserUseCase;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.out.PlatformUserRepository;
import com.lirmo.multitenate.shared.models.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class GetPlatformUserService implements GetPlatformUserUseCase {

  private final PlatformUserRepository userRepository;
  private final PlatformUserLookupHelper lookupHelper;

  @Override
  public PlatformUser getUser( final String userId) {
    return this.lookupHelper.requireActiveUser( userId);
  }

  @Override
  public PageResult<PlatformUser> listUsers( final int page, final int size) {
    return this.userRepository.findAll( page, size);
  }
}