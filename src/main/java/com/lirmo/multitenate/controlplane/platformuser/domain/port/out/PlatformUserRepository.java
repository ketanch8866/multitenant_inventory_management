package com.lirmo.multitenate.controlplane.platformuser.domain.port.out;

import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.shared.models.PageResult;

import java.util.Optional;

public interface PlatformUserRepository {
  boolean existsByUsernameAndDeletedFalse(final String username);

  boolean existsByEmailAndDeletedFalse(final String email);

  PlatformUser save(final PlatformUser user);

  Optional<PlatformUser> findByIdAndDeletedFalse(final String id);
  Optional<PlatformUser> findByUsernameAndDeletedFalse(final String username);
  PageResult<PlatformUser> findAll(final int page,final int size);
}
