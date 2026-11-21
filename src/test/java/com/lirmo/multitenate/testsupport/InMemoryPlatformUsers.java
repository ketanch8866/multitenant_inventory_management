package com.lirmo.multitenate.testsupport;

import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.out.PlatformUserRepository;
import com.lirmo.multitenate.shared.models.PageResult;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class InMemoryPlatformUsers implements PlatformUserRepository {

  private final Map<String, PlatformUser> byId = new LinkedHashMap<>();

  public InMemoryPlatformUsers(final PlatformUser... users) {
    for (final PlatformUser user : users) {
      this.byId.put(user.getId(), user);
    }
  }

  public PlatformUser get(final String id) {
    return this.byId.get(id);
  }

  public void remove(final String id) {
    this.byId.remove(id);
  }

  @Override
  public boolean existsByUsernameAndDeletedFalse(final String username) {
    return findByUsernameAndDeletedFalse(username).isPresent();
  }

  @Override
  public boolean existsByEmailAndDeletedFalse(final String email) {
    return this.byId.values().stream().anyMatch(user -> !user.isDeleted() && user.getEmail().equals(email));
  }

  @Override
  public PlatformUser save(final PlatformUser user) {
    this.byId.put(user.getId(), user);
    return user;
  }

  @Override
  public Optional<PlatformUser> findByIdAndDeletedFalse(final String id) {
    return Optional.ofNullable(this.byId.get(id)).filter(user -> !user.isDeleted());
  }

  @Override
  public Optional<PlatformUser> findByUsernameAndDeletedFalse(final String username) {
    return this.byId.values().stream()
        .filter(user -> !user.isDeleted() && user.getUsername().equals(username))
        .findFirst();
  }

  @Override
  public PageResult<PlatformUser> findAll(final int page, final int size) {
    return new PageResult<>(List.copyOf(this.byId.values()), page, size, this.byId.size(), 1);
  }
}
