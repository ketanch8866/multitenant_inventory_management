package com.lirmo.multitenate.controlplane.tenant.application.usecases.support;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantSchemaOutdatedException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaMigrationPolicy;
import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaVersion;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantDbCredentials;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantSchemaCandidate;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantSchemaStateRepository;
import com.lirmo.multitenate.shared.crypto.AesGcmSecretCipher;
import com.lirmo.multitenate.shared.crypto.CryptoProperties;
import com.lirmo.multitenate.shared.crypto.SecretCryptoException;
import com.lirmo.multitenate.testsupport.InMemoryTenantCredentialRepository;
import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TenantConnectionAdmissionTest {

  private static final String PASSWORD = "the-password-aaaaaaaaaaaa";

  private final Map<String, SchemaVersion> recorded = new HashMap<>();
  private final InMemoryTenantCredentialRepository repository = new InMemoryTenantCredentialRepository();
  private final SchemaMigrationPolicy policy =
      new SchemaMigrationPolicy(1, Duration.ofSeconds(30), Duration.ofHours(1), Duration.ofSeconds(45));
  private final TenantCredentialVault vault = new TenantCredentialVault(
      this.repository, new AesGcmSecretCipher(new CryptoProperties("k1", randomKey(), null, null)), Clock.systemUTC());
  private final TenantConnectionAdmission admission = new TenantConnectionAdmission(
      new TenantSchemaGate(new StateStub(this.recorded), () -> SchemaVersion.of("3"), this.policy), this.vault, this.policy);

  private static String randomKey() {
    final byte[] key = new byte[32];
    new SecureRandom().nextBytes(key);
    return Base64.getEncoder().encodeToString(key);
  }

  @Test
  void aReadyTenantGetsItsOwnRole() {
    ready("t1");

    final TenantDbCredentials credentials = this.admission.admit("t1");

    assertEquals("t_abc", credentials.user());
    assertEquals(PASSWORD, credentials.password());
  }

  @Test
  void aTenantWhoseSchemaIsBehindIsRefusedBeforeAnyCredentialIsRead() {
    this.recorded.put("t1", SchemaVersion.of("2"));
    this.vault.store("t1", new TenantDbCredentials("t_abc", PASSWORD));

    assertThrows(TenantSchemaOutdatedException.class, () -> this.admission.admit("t1"));

    assertEquals(0, this.repository.lookups());
  }

  @Test
  void aTenantWithoutAStoredRoleIsToldWhenToComeBack() {
    this.recorded.put("t1", SchemaVersion.of("3"));

    final TenantSchemaOutdatedException refused =
        assertThrows(TenantSchemaOutdatedException.class, () -> this.admission.admit("t1"));

    assertEquals(45, refused.getRetryAfterSeconds());
  }

  @Test
  void aTenantWithAnUnfinishedRotationIsRefusedEvenThoughItHasCredentials() {
    ready("t1");
    this.vault.beginRotation("t1", "the-new-password-aaaaaaa");

    final TenantSchemaOutdatedException refused =
        assertThrows(TenantSchemaOutdatedException.class, () -> this.admission.admit("t1"));

    assertEquals(45, refused.getRetryAfterSeconds());
  }

  @Test
  void aRotationThatWasCompletedNoLongerBlocksTheTenantAndTheNewPasswordIsUsed() {
    ready("t1");
    this.vault.beginRotation("t1", "the-new-password-aaaaaaa");
    this.vault.completeRotation("t1");

    assertEquals("the-new-password-aaaaaaa", this.admission.admit("t1").password());
  }

  @Test
  void aPasswordThatCannotBeDecryptedFailsLoudlyInsteadOfLookingLikeAMissingRole() {
    ready("t1");
    this.recorded.put("t2", SchemaVersion.of("3"));
    this.repository.putRow("t2", this.repository.row("t1"));

    assertThrows(SecretCryptoException.class, () -> this.admission.admit("t2"));
  }

  @Test
  void theMessageForTheClientMentionsNeitherRolesNorRotations() {
    this.recorded.put("t1", SchemaVersion.of("3"));

    final TenantSchemaOutdatedException refused =
        assertThrows(TenantSchemaOutdatedException.class, () -> this.admission.admit("t1"));

    assertEquals("The tenant's database is being updated. Please retry shortly.", refused.getMessage());
  }

  private void ready(final String tenantId) {
    this.recorded.put(tenantId, SchemaVersion.of("3"));
    this.vault.store(tenantId, new TenantDbCredentials("t_abc", PASSWORD));
  }

  private record StateStub(
      Map<String, SchemaVersion> recorded) implements TenantSchemaStateRepository {

    @Override
    public Optional<SchemaVersion> findVersion(final String tenantId) {
      return Optional.ofNullable(this.recorded.get(tenantId));
    }

    @Override
    public List<TenantSchemaCandidate> findActiveCandidates() {
      throw new UnsupportedOperationException();
    }

    @Override
    public void recordMigrated(final String tenantId, final SchemaVersion version, final Instant at) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void recordFailed(final String tenantId, final String error, final Instant at) {
      throw new UnsupportedOperationException();
    }
  }
}
