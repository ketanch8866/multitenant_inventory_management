package com.lirmo.multitenate.controlplane.authentication.infrastructure.user;


import com.lirmo.multitenate.controlplane.authentication.domain.port.out.AuthUserLookupPort;
import com.lirmo.multitenate.controlplane.authentication.models.AuthenticatedUser;
import com.lirmo.multitenate.controlplane.user.domain.model.User;  
import com.lirmo.multitenate.controlplane.user.domain.port.out.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
public class UserAuthLookupAdapter implements AuthUserLookupPort {

  private final UserRepository userRepository;

  @Override
  public Optional<AuthenticatedUser> findByUsername(final String tenantId, final String username) {
    return this.userRepository.findByTenantIdAndUsername(tenantId, username).map(this::toAuthenticatedUser);
  }

  @Override
  public Optional<AuthenticatedUser> findById(final String tenantId, final String userId) {
    return this.userRepository.findByTenantIdAndId(tenantId, userId).map(this::toAuthenticatedUser);
  }

  private AuthenticatedUser toAuthenticatedUser(final User user) {
    return new AuthenticatedUser(
        user.getId(),
        user.getTenantId(),
        user.getUsername(),
        user.getPassword(),                                   // was getPasswordHash() — doesn't exist
        user.getRoles(),
        user.getFullName(),
        !Boolean.TRUE.equals(user.getDeleted())                // was isEnabled() — doesn't exist; enabled = not soft-deleted
    );
  }
}
