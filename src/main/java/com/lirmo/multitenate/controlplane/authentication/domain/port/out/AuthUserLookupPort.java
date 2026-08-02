package com.lirmo.multitenate.controlplane.authentication.domain.port.out;

import com.lirmo.multitenate.controlplane.authentication.models.AuthenticatedUser;

import java.util.Optional;

public interface AuthUserLookupPort {

  Optional<AuthenticatedUser> findByUsername(String tenantId, String username);

  Optional<AuthenticatedUser> findById(String tenantId, String userId);
}
