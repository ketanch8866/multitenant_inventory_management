package com.lirmo.multitenate.controlplane.user.application.usecases;

import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;
import com.lirmo.multitenate.controlplane.authentication.domain.port.in.RefreshTokenUseCase;
import com.lirmo.multitenate.controlplane.user.application.usecases.support.UserLookupHelper;
import com.lirmo.multitenate.controlplane.user.domain.model.User;
import com.lirmo.multitenate.controlplane.user.domain.port.in.DeleteUserUseCase;
import com.lirmo.multitenate.controlplane.user.domain.port.out.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
public class DeleteUserService implements DeleteUserUseCase {

  private final UserRepository userRepository;
  private final UserLookupHelper lookupHelper;
  private final RefreshTokenUseCase refreshTokens;

  @Override
  public User deleteUser(final String tenantId, final String userId, final String deletedBy) {
    final User existing = this.lookupHelper.requireActiveUser(tenantId, userId);

    final User deletedUser = existing.toBuilder()
        .deleted(true)
        .updatedAt(Instant.now())
        .updatedBy(deletedBy)
        .build();

    final User saved = this.userRepository.save(deletedUser);
    this.refreshTokens.revokeSessionsOf(TokenClaims.PrincipalType.TENANT_USER, saved.getId());
    log.info("User soft-deleted - userId: {}, tenant: {}, by: {}", userId, tenantId, deletedBy);
    return saved;
  }
}
