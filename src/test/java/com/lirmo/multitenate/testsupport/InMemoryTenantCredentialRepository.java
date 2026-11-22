package com.lirmo.multitenate.testsupport;

import com.lirmo.multitenate.controlplane.tenant.domain.model.StoredCredentials;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantCredentialRepository;
import com.lirmo.multitenate.shared.crypto.SecretCipher;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The credentials table, in memory, with the little a test needs to look inside it. */
public final class InMemoryTenantCredentialRepository implements TenantCredentialRepository {

  private final Map<String, StoredCredentials> rows = new HashMap<>();
  private final Map<String, SecretCipher.Encrypted> pending = new HashMap<>();
  private List<String> dueTenantIds = List.of();
  private Instant lastCutoff;
  private int lastLimit;
  private int lookups;

  public StoredCredentials row(final String tenantId) {
    return this.rows.get(tenantId);
  }

  public void putRow(final String tenantId, final StoredCredentials row) {
    this.rows.put(tenantId, row);
  }

  public SecretCipher.Encrypted pendingOf(final String tenantId) {
    return this.pending.get(tenantId);
  }

  public void putPending(final String tenantId, final SecretCipher.Encrypted password) {
    this.pending.put(tenantId, password);
  }

  /** What findTenantIdsDueForRotation will answer. */
  public void dueFor(final List<String> tenantIds) {
    this.dueTenantIds = List.copyOf(tenantIds);
  }

  public Instant lastCutoff() {
    return this.lastCutoff;
  }

  public int lastLimit() {
    return this.lastLimit;
  }

  /** How many times anybody looked the credentials or a pending rotation up. */
  public int lookups() {
    return this.lookups;
  }

  @Override
  public Optional<StoredCredentials> find(final String tenantId) {
    this.lookups++;
    return Optional.ofNullable(this.rows.get(tenantId));
  }

  @Override
  public void save(final String tenantId, final String user, final SecretCipher.Encrypted password, final Instant at) {
    this.rows.put(tenantId, new StoredCredentials(user, password, at, null));
  }

  @Override
  public Optional<SecretCipher.Encrypted> findPending(final String tenantId) {
    this.lookups++;
    return Optional.ofNullable(this.pending.get(tenantId));
  }

  @Override
  public void savePending(final String tenantId, final SecretCipher.Encrypted password) {
    if (!this.rows.containsKey(tenantId)) {
      throw new IllegalStateException("A rotation needs stored credentials, and tenant " + tenantId + " has none");
    }
    this.pending.put(tenantId, password);
  }

  @Override
  public void promotePending(final String tenantId, final Instant at) {
    final SecretCipher.Encrypted next = this.pending.remove(tenantId);
    if (next != null) {
      final StoredCredentials old = this.rows.get(tenantId);
      this.rows.put(tenantId, new StoredCredentials(old.user(), next, old.createdAt(), at));
    }
  }

  @Override
  public List<String> findTenantIdsDueForRotation(final Instant cutoff, final int limit) {
    this.lastCutoff = cutoff;
    this.lastLimit = limit;
    return this.dueTenantIds;
  }
}
