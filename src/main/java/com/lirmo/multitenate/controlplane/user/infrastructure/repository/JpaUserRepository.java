package com.lirmo.multitenate.controlplane.user.infrastructure.repository;

import com.lirmo.multitenate.controlplane.user.infrastructure.entity.UserEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface JpaUserRepository extends JpaRepository<UserEntity, String> {

  Optional<UserEntity> findByTenant_IdAndIdAndDeletedFalse(String tenantId, String id);

  Optional<UserEntity> findByTenant_IdAndUsernameAndDeletedFalse(String tenantId, String username);

  Optional<UserEntity> findByTenant_IdAndEmailAndDeletedFalse(String tenantId, String email);

  boolean existsByTenant_IdAndUsernameAndDeletedFalse(String tenantId, String username);

  boolean existsByTenant_IdAndEmailAndDeletedFalse(String tenantId, String email);

  Page<UserEntity> findAllByTenant_IdAndDeletedFalse(String tenantId, Pageable pageable);

}
