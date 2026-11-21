package com.lirmo.multitenate.controlplane.tenant.application.usecases.support;

import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantDbCredentials;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantCredentialRepository;
import com.lirmo.multitenate.shared.crypto.SecretCipher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Optional;

/**
 * The only place a tenant database password is encrypted or decrypted. The tenant id is the cipher context.
 */
@Component
@RequiredArgsConstructor
public class TenantCredentialVault {

  private final TenantCredentialRepository repository;
  private final SecretCipher cipher;
  private final Clock clock;

  public Optional<TenantDbCredentials> find(final String tenantId) {
    return this.repository.find(tenantId)
        .map(stored -> new TenantDbCredentials(stored.user(), this.cipher.decrypt(stored.password(), tenantId)));
  }

  public void store(final String tenantId, final TenantDbCredentials credentials) {
    this.repository.save(tenantId, credentials.user(), this.cipher.encrypt(credentials.password(), tenantId), this.clock.instant());
  }
}
