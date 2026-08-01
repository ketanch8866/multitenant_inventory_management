package com.lirmo.multitenate.controlplane.user.infrastructure.adapter;

import com.lirmo.multitenate.controlplane.user.domain.model.User;
import com.lirmo.multitenate.controlplane.user.domain.port.out.UserRepository;
import com.lirmo.multitenate.controlplane.user.infrastructure.entity.UserEntity;
import com.lirmo.multitenate.controlplane.user.infrastructure.mapper.UserPersistenceMapper;
import com.lirmo.multitenate.controlplane.user.infrastructure.repository.JpaUserRepository;
import com.lirmo.multitenate.shared.models.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class UserRepositoryAdapter implements UserRepository {

  private final JpaUserRepository jpaRepo;
  private final UserPersistenceMapper mapper;

  @Override
  public User save(final User user) {
    final var entity = this.mapper.toEntity(user);
    final var saved = this.jpaRepo.save(entity);
    return this.mapper.toDomain(saved);
  }

  @Override
  public Optional<User> findByTenantIdAndId(final String tenantId, final String userId) {
    return this.jpaRepo.findByTenant_IdAndIdAndDeletedFalse(tenantId, userId).map(this.mapper::toDomain);
  }

  @Override
  public Optional<User> findByTenantIdAndUsername(final String tenantId, final String username) {
    return this.jpaRepo.findByTenant_IdAndUsernameAndDeletedFalse(tenantId, username).map(this.mapper::toDomain);
  }

  @Override
  public Optional<User> findByTenantIdAndEmail(final String tenantId, final String email) {
    return this.jpaRepo.findByTenant_IdAndEmailAndDeletedFalse(tenantId, email).map(this.mapper::toDomain);
  }

  @Override
  public boolean existsByTenantIdAndUsernameAndDeletedFalse(final String tenantId, final String username) {
    return this.jpaRepo.existsByTenant_IdAndUsernameAndDeletedFalse(tenantId, username);
  }

  @Override
  public boolean existsByTenantIdAndEmailAndDeletedFalse(final String tenantId, final String email) {
    return this.jpaRepo.existsByTenant_IdAndEmailAndDeletedFalse(tenantId, email);
  }

  @Override
  public PageResult<User> findAllByTenantId(final String tenantId, final int page, final int size) {
    final Page<UserEntity> result = this.jpaRepo.findAllByTenant_IdAndDeletedFalse(tenantId, PageRequest.of(page, size));
    return new PageResult<>(
        result.getContent().stream().map(this.mapper::toDomain).toList(),
        result.getNumber(),
        result.getSize(),
        result.getTotalElements(),
        result.getTotalPages()
    );
  }
}
