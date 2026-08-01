package com.lirmo.multitenate.controlplane.user.application.usecases.support;

import com.lirmo.multitenate.controlplane.user.domain.model.User;
import com.lirmo.multitenate.controlplane.user.domain.port.out.UserRepository;
import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class UserLookupHelper {

  private final UserRepository userRepository;

  public User requireActiveUser(final String tenantId, final String userId) {
    final User user = this.userRepository.findByTenantIdAndId(tenantId, userId)
        .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));

    if (Boolean.TRUE.equals(user.getDeleted())) {
      throw new ResourceNotFoundException("User not found: " + userId);
    }
    return user;
  }

  public String normalize(final String value) {
    return value == null ? null : value.trim().toLowerCase();
  }
}