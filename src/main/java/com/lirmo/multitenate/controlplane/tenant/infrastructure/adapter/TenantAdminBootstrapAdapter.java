package com.lirmo.multitenate.controlplane.tenant.infrastructure.adapter;


import com.lirmo.multitenate.configuration.tenantConfig.TenantContext;
import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantAdminBootstrapPort;
import com.lirmo.multitenate.controlplane.user.domain.model.User;
import com.lirmo.multitenate.controlplane.user.domain.model.UserRole;
import com.lirmo.multitenate.controlplane.user.domain.port.out.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Set;

@Component
@RequiredArgsConstructor
@Slf4j
public class TenantAdminBootstrapAdapter implements TenantAdminBootstrapPort {

  private final UserRepository userRepository;

  @Override
  public void bootstrapAdminUser(final String tenantId, final DbName dbName, final String username, final String email, final String fullName, final String passwordHash) {

    TenantContext.setCurrentTenant(tenantId);
    try {
      final String[] nameParts = fullName.trim().split("\\s+", 2);
      final User admin = User.builder()

          .tenantId(tenantId).username(username).email(email).password(passwordHash).roles(Set.of(UserRole.ROLE_COMPANY_ADMIN)).firstName(nameParts[0]).lastName(nameParts.length > 1 ? nameParts[1] : "").createdAt(Instant.now()).createdBy("system:tenant-provisioning").deleted(false).build();

      admin.validate();

      User saved = userRepository.save(admin);

      log.info("Saved tenant admin id={}", saved.getId());
    } catch (Exception e) {

      log.error("Bootstrap failed", e);

      throw e;
    } finally {
      TenantContext.clear();
    }
  }
}
