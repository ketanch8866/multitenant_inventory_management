package com.lirmo.multitenate.controlplane.platformuser.domain.port.in;

import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.shared.models.PageResult;

public interface GetPlatformUserUseCase {
  PlatformUser getUser( String userId);
  PageResult<PlatformUser> listUsers( int page, int size);
}
