package com.lirmo.multitenate.controlplane.user.domain.port.out;

import com.lirmo.multitenate.controlplane.user.domain.model.User;
import com.lirmo.multitenate.shared.models.PageResult;

import java.util.Optional;

public interface UserRepository {
  User save(User user);

  Optional<User> findByTenantIdAndId(String tenantId, String userId);

  Optional<User> findByTenantIdAndUsername(String tenantId, String username);

  Optional<User> findByTenantIdAndEmail(String tenantId, String email);

  boolean existsByTenantIdAndEmailAndDeletedFalse(String tenantId, String email);

  boolean existsByTenantIdAndUsernameAndDeletedFalse(String tenantId, String username);

  PageResult<User> findAllByTenantId(String tenantId, int page, int size);
}
