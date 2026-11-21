package com.lirmo.multitenate.controlplane.tenant.domain.port.out;

import com.lirmo.multitenate.controlplane.tenant.domain.model.StoredCredentials;
import com.lirmo.multitenate.shared.crypto.SecretCipher;

import java.time.Instant;
import java.util.Optional;

public interface TenantCredentialRepository {

  Optional<StoredCredentials> find(String tenantId);

  /** Creates the row, or replaces the user and password of the existing one and stamps the rotation time. */
  void save(String tenantId, String user, SecretCipher.Encrypted password, Instant at);
}
