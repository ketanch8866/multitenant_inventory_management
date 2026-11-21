package com.lirmo.multitenate.controlplane.platformuser.application.usecases;


import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;
import com.lirmo.multitenate.controlplane.authentication.domain.port.in.RefreshTokenUseCase;
import com.lirmo.multitenate.controlplane.platformuser.application.usecases.support.PlatformUserLookupHelper;
import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.in.DeletePlatformUserUseCase;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.out.PlatformUserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
public class DeletePlatformUserService implements DeletePlatformUserUseCase {

  private final PlatformUserRepository userRepository;
  private final PlatformUserLookupHelper lookupHelper;
  private final RefreshTokenUseCase refreshTokens;

  @Override
  public void deleteUser(final String userId, final String deletedBy) {
    final PlatformUser existing = this.lookupHelper.requireActiveUser(userId);

    final PlatformUser deletedUser = existing.toBuilder()
        .deleted(true)
        .updatedAt(Instant.now())
        .updatedBy(deletedBy)
        .build();

    this.userRepository.save(deletedUser);
    this.refreshTokens.revokeSessionsOf(TokenClaims.PrincipalType.PLATFORM_USER, userId);
    log.info("User soft-deleted - userId: {}, by: {}", userId, deletedBy);
  }
}

