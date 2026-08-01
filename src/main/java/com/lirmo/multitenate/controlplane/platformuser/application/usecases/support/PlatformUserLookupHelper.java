package com.lirmo.multitenate.controlplane.platformuser.application.usecases.support;

import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.out.PlatformUserRepository;
import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PlatformUserLookupHelper {

  private final PlatformUserRepository userRepository;

  public PlatformUser requireActiveUser( final String userId) {
    final PlatformUser user = this.userRepository.findByIdAndDeletedFalse(userId)
        .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));

    if (user.isDeleted()) {
      throw new ResourceNotFoundException("User not found: " + userId);
    }
    return user;
  }

  public String normalize(final String value) {
    return value == null ? null : value.trim().toLowerCase();
  }
}