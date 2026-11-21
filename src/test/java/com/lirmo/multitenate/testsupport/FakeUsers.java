package com.lirmo.multitenate.testsupport;

import com.lirmo.multitenate.controlplane.user.domain.model.User;
import com.lirmo.multitenate.controlplane.user.domain.port.out.UserRepository;
import com.lirmo.multitenate.shared.models.PageResult;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class FakeUsers implements UserRepository {

  private final Map<String, User> byId = new LinkedHashMap<>();

  public FakeUsers(final User... users) {
    for (final User user : users) {
      this.byId.put(user.getId(), user);
    }
  }

  public User get(final String id) {
    return this.byId.get(id);
  }

  @Override
  public User save(final User user) {
    this.byId.put(user.getId(), user);
    return user;
  }

  @Override
  public Optional<User> findByTenantIdAndId(final String tenantId, final String userId) {
    return Optional.ofNullable(this.byId.get(userId)).filter(user -> user.getTenantId().equals(tenantId));
  }

  @Override
  public Optional<User> findByTenantIdAndUsername(final String tenantId, final String username) {
    return this.byId.values().stream()
        .filter(user -> user.getTenantId().equals(tenantId) && user.getUsername().equals(username))
        .findFirst();
  }

  @Override
  public Optional<User> findByTenantIdAndEmail(final String tenantId, final String email) {
    return this.byId.values().stream()
        .filter(user -> user.getTenantId().equals(tenantId) && user.getEmail().equals(email))
        .findFirst();
  }

  @Override
  public boolean existsByTenantIdAndEmailAndDeletedFalse(final String tenantId, final String email) {
    return findByTenantIdAndEmail(tenantId, email).filter(user -> !Boolean.TRUE.equals(user.getDeleted())).isPresent();
  }

  @Override
  public boolean existsByTenantIdAndUsernameAndDeletedFalse(final String tenantId, final String username) {
    return findByTenantIdAndUsername(tenantId, username)
        .filter(user -> !Boolean.TRUE.equals(user.getDeleted())).isPresent();
  }

  @Override
  public PageResult<User> findAllByTenantId(final String tenantId, final int page, final int size) {
    return new PageResult<>(List.copyOf(this.byId.values()), page, size, this.byId.size(), 1);
  }
}
