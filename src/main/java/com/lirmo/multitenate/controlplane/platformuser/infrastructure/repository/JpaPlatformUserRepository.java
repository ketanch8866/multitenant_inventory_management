package com.lirmo.multitenate.controlplane.platformuser.infrastructure.repository;

import com.lirmo.multitenate.controlplane.platformuser.infrastructure.entity.PlatformUserEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface JpaPlatformUserRepository extends JpaRepository<PlatformUserEntity,String> {
  Optional<PlatformUserEntity> findByUsernameAndDeletedFalse(String username);

  boolean existsByUsernameAndDeletedFalse(String username);
  boolean existsByEmailAndDeletedFalse(String email);
  Optional<PlatformUserEntity> findByIdAndDeletedFalse(String id);
  Page<PlatformUserEntity> findAllByDeletedFalse(Pageable pageable);
}
