package com.lirmo.multitenate.controlplane.platformuser.infrastructure.adapter;

import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.out.PlatformUserRepository;
import com.lirmo.multitenate.controlplane.platformuser.infrastructure.entity.PlatformUserEntity;
import com.lirmo.multitenate.controlplane.platformuser.infrastructure.mapper.PlatformUserPersistenceMapper;
import com.lirmo.multitenate.controlplane.platformuser.infrastructure.repository.JpaPlatformUserRepository;
import com.lirmo.multitenate.shared.models.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.stream.Collectors;

@Repository
@RequiredArgsConstructor
public class PlatformAdminRepositoryAdapter
    implements PlatformUserRepository {

  private final JpaPlatformUserRepository jpaRepository;
  private final PlatformUserPersistenceMapper mapper;

  @Override
  public boolean existsByUsernameAndDeletedFalse(final String username) {
    return this.jpaRepository.existsByUsernameAndDeletedFalse(username);
  }
  @Override
  public boolean existsByEmailAndDeletedFalse(final String email) {
    return this.jpaRepository.existsByEmailAndDeletedFalse(email);
  }

  @Override
  public PlatformUser save(final PlatformUser user) {
    return this.mapper.toDomain(
        this.jpaRepository.save(
            this.mapper.toEntity(user)
        )
    );
  }

  @Override
  public Optional<PlatformUser> findByIdAndDeletedFalse(String id) {
    return this.jpaRepository.findByIdAndDeletedFalse(id).map(this.mapper::toDomain);
  }

  @Override
  public PageResult<PlatformUser> findAll(int page, int size) {
    final Page<PlatformUserEntity> result = this.jpaRepository.findAllByDeletedFalse(PageRequest.of(page,size));
    return new PageResult<>(
        result.stream().map(this.mapper::toDomain).collect(Collectors.toList()),
        result.getNumber(),
        result.getSize(),
        result.getTotalElements(),
        result.getTotalPages()
    );
  }
  @Override
  public Optional<PlatformUser> findByUsernameAndDeletedFalse(String username) {
    return this.jpaRepository.findByUsernameAndDeletedFalse(username).map(this.mapper::toDomain);
  }
}
