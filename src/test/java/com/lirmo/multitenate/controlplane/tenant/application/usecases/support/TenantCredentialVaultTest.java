package com.lirmo.multitenate.controlplane.tenant.application.usecases.support;

import com.lirmo.multitenate.controlplane.tenant.domain.model.StoredCredentials;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantDbCredentials;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantCredentialRepository;
import com.lirmo.multitenate.shared.crypto.AesGcmSecretCipher;
import com.lirmo.multitenate.shared.crypto.CryptoProperties;
import com.lirmo.multitenate.shared.crypto.SecretCipher;
import com.lirmo.multitenate.shared.crypto.SecretCryptoException;
import com.lirmo.multitenate.testsupport.MutableClock;
import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TenantCredentialVaultTest {

  private final InMemoryRepository repository = new InMemoryRepository();
  private final SecretCipher cipher = new AesGcmSecretCipher(new CryptoProperties("k1", randomKey(), null, null));
  private final MutableClock clock = new MutableClock(Instant.parse("2026-11-09T10:00:00Z"));
  private final TenantCredentialVault vault = new TenantCredentialVault(this.repository, this.cipher, this.clock);

  private static String randomKey() {
    final byte[] key = new byte[32];
    new SecureRandom().nextBytes(key);
    return Base64.getEncoder().encodeToString(key);
  }

  @Test
  void whatWasStoredComesBackDecrypted() {
    this.vault.store("tenant-1", new TenantDbCredentials("t_abc", "the-password-aaaaaaaaaaaa"));

    final Optional<TenantDbCredentials> found = this.vault.find("tenant-1");

    assertEquals("t_abc", found.orElseThrow().user());
    assertEquals("the-password-aaaaaaaaaaaa", found.orElseThrow().password());
  }

  @Test
  void aTenantWithoutCredentialsHasNone() {
    assertEquals(Optional.empty(), this.vault.find("tenant-1"));
  }

  @Test
  void theRepositoryOnlyEverSeesCiphertext() {
    this.vault.store("tenant-1", new TenantDbCredentials("t_abc", "the-password-aaaaaaaaaaaa"));

    final String stored = new String(this.repository.rows.get("tenant-1").password().bytes(), java.nio.charset.StandardCharsets.ISO_8859_1);

    assertFalse(stored.contains("the-password"));
  }

  @Test
  void theTenantIdIsBoundIntoTheCiphertext() {
    this.vault.store("tenant-1", new TenantDbCredentials("t_abc", "the-password-aaaaaaaaaaaa"));
    this.repository.rows.put("tenant-2", this.repository.rows.get("tenant-1"));

    assertThrows(SecretCryptoException.class, () -> this.vault.find("tenant-2"));
  }

  @Test
  void storingAgainReplacesTheCredentials() {
    this.vault.store("tenant-1", new TenantDbCredentials("t_abc", "the-first-password-aaaaa"));
    this.vault.store("tenant-1", new TenantDbCredentials("t_abc", "the-second-password-aaaa"));

    assertEquals("the-second-password-aaaa", this.vault.find("tenant-1").orElseThrow().password());
  }

  @Test
  void theTimeComesFromTheClock() {
    this.vault.store("tenant-1", new TenantDbCredentials("t_abc", "the-password-aaaaaaaaaaaa"));

    assertEquals(Instant.parse("2026-11-09T10:00:00Z"), this.repository.rows.get("tenant-1").createdAt());
  }

  private static final class InMemoryRepository implements TenantCredentialRepository {
    private final Map<String, StoredCredentials> rows = new HashMap<>();

    @Override
    public Optional<StoredCredentials> find(final String tenantId) {
      return Optional.ofNullable(this.rows.get(tenantId));
    }

    @Override
    public void save(final String tenantId, final String user, final SecretCipher.Encrypted password, final Instant at) {
      this.rows.put(tenantId, new StoredCredentials(user, password, at, null));
    }
  }
}
