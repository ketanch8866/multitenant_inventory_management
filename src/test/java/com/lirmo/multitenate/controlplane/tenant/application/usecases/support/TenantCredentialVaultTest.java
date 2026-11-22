package com.lirmo.multitenate.controlplane.tenant.application.usecases.support;

import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantDbCredentials;
import com.lirmo.multitenate.shared.crypto.AesGcmSecretCipher;
import com.lirmo.multitenate.shared.crypto.CryptoProperties;
import com.lirmo.multitenate.shared.crypto.SecretCipher;
import com.lirmo.multitenate.shared.crypto.SecretCryptoException;
import com.lirmo.multitenate.testsupport.InMemoryTenantCredentialRepository;
import com.lirmo.multitenate.testsupport.MutableClock;
import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class TenantCredentialVaultTest {

  private final InMemoryTenantCredentialRepository repository = new InMemoryTenantCredentialRepository();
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

    final String stored = new String(this.repository.row("tenant-1").password().bytes(), java.nio.charset.StandardCharsets.ISO_8859_1);

    assertFalse(stored.contains("the-password"));
  }

  @Test
  void theTenantIdIsBoundIntoTheCiphertext() {
    this.vault.store("tenant-1", new TenantDbCredentials("t_abc", "the-password-aaaaaaaaaaaa"));
    this.repository.putRow("tenant-2", this.repository.row("tenant-1"));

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

    assertEquals(Instant.parse("2026-11-09T10:00:00Z"), this.repository.row("tenant-1").createdAt());
  }

  @Test
  void aRotationIsPendingFromItsBeginningUntilItIsCompleted() {
    this.vault.store("tenant-1", new TenantDbCredentials("t_abc", "the-old-password-aaaaaaa"));
    assertFalse(this.vault.rotationPending("tenant-1"));

    this.vault.beginRotation("tenant-1", "the-new-password-aaaaaaa");
    assertTrue(this.vault.rotationPending("tenant-1"));

    this.vault.completeRotation("tenant-1");
    assertFalse(this.vault.rotationPending("tenant-1"));
  }

  @Test
  void theActivePasswordKeepsWorkingWhileARotationIsPending() {
    this.vault.store("tenant-1", new TenantDbCredentials("t_abc", "the-old-password-aaaaaaa"));

    this.vault.beginRotation("tenant-1", "the-new-password-aaaaaaa");

    assertEquals("the-old-password-aaaaaaa", this.vault.find("tenant-1").orElseThrow().password());
    assertEquals(Optional.of("the-new-password-aaaaaaa"), this.vault.pendingPassword("tenant-1"));
  }

  @Test
  void completingARotationMakesThePendingPasswordTheActiveOneAndStampsTheTime() {
    this.vault.store("tenant-1", new TenantDbCredentials("t_abc", "the-old-password-aaaaaaa"));
    this.vault.beginRotation("tenant-1", "the-new-password-aaaaaaa");
    this.clock.advance(Duration.ofMinutes(5));

    this.vault.completeRotation("tenant-1");

    assertEquals("the-new-password-aaaaaaa", this.vault.find("tenant-1").orElseThrow().password());
    assertEquals("t_abc", this.vault.find("tenant-1").orElseThrow().user());
    assertEquals(Optional.empty(), this.vault.pendingPassword("tenant-1"));
    assertEquals(Instant.parse("2026-11-09T10:05:00Z"), this.repository.row("tenant-1").rotatedAt());
  }

  @Test
  void thePendingPasswordIsEncryptedAndBoundToTheTenantToo() {
    this.vault.store("tenant-1", new TenantDbCredentials("t_abc", "the-old-password-aaaaaaa"));
    this.vault.beginRotation("tenant-1", "the-new-password-aaaaaaa");

    final String raw = new String(this.repository.pendingOf("tenant-1").bytes(), java.nio.charset.StandardCharsets.ISO_8859_1);
    this.repository.putPending("tenant-2", this.repository.pendingOf("tenant-1"));

    assertFalse(raw.contains("the-new-password"));
    assertThrows(SecretCryptoException.class, () -> this.vault.pendingPassword("tenant-2"));
  }

  @Test
  void aTenantWithNoRotationUnderWayHasNoPendingPassword() {
    this.vault.store("tenant-1", new TenantDbCredentials("t_abc", "the-old-password-aaaaaaa"));

    assertEquals(Optional.empty(), this.vault.pendingPassword("tenant-1"));
    assertFalse(this.vault.rotationPending("tenant-1"));
  }
}
