package com.lirmo.multitenate.controlplane.tenant.domain.port.out;

import com.lirmo.multitenate.controlplane.tenant.domain.model.StoredCredentials;
import com.lirmo.multitenate.shared.crypto.SecretCipher;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface TenantCredentialRepository {

  Optional<StoredCredentials> find(String tenantId);

  /**
   * Creates the row, or replaces the user and password of the existing one and stamps the rotation time.
   */
  void save(String tenantId, String user, SecretCipher.Encrypted password, Instant at);

  /**
   * The password a rotation is moving to, if one is under way.
   */
  Optional<SecretCipher.Encrypted> findPending(String tenantId);

  /**
   * Records the password a rotation is about to give the role. The tenant must already have stored credentials.
   */
  void savePending(String tenantId, SecretCipher.Encrypted password);

  /**
   * Makes the pending password the password and stamps the rotation time. Does nothing when none is pending.
   */
  void promotePending(String tenantId, Instant at);

  /**
   * Active tenants whose password was last set before the cutoff and that have no rotation under way, oldest first.
   */
  List<String> findTenantIdsDueForRotation(Instant cutoff, int limit);
}
