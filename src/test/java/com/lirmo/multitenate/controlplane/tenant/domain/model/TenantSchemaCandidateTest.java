package com.lirmo.multitenate.controlplane.tenant.domain.model;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TenantSchemaCandidateTest {

  private static final Instant NOW = Instant.parse("2026-11-07T10:00:00Z");
  private static final SchemaVersion V1 = SchemaVersion.of("1");
  private static final SchemaVersion V2 = SchemaVersion.of("2");
  private static final TenantMigrationTarget TARGET = new TenantMigrationTarget("shard.test", 5432, "tenant_a");

  private final SchemaMigrationPolicy policy =
      new SchemaMigrationPolicy(4, Duration.ofSeconds(30), Duration.ofMinutes(10), Duration.ofSeconds(30));

  @Test
  void aTenantWithNoRecordedVersionIsBehind() {
    assertTrue(candidate(null, SchemaMigrationStatus.NOT_STARTED, 0, null).isBehind(V1));
  }

  @Test
  void aTenantBelowTheRequiredVersionIsBehind() {
    assertTrue(candidate(V1, SchemaMigrationStatus.MIGRATED, 0, null).isBehind(V2));
  }

  @Test
  void aTenantAtOrAboveTheRequiredVersionIsNotBehind() {
    assertFalse(candidate(V2, SchemaMigrationStatus.MIGRATED, 0, null).isBehind(V2));
    assertFalse(candidate(V2, SchemaMigrationStatus.MIGRATED, 0, null).isBehind(V1));
  }

  @Test
  void aTenantThatNeverFailedIsAlwaysDue() {
    assertTrue(candidate(null, SchemaMigrationStatus.NOT_STARTED, 0, null).isDue(NOW, this.policy));
    assertTrue(candidate(V1, SchemaMigrationStatus.MIGRATED, 0, NOW).isDue(NOW, this.policy));
  }

  @Test
  void aFailedTenantIsNotDueUntilItsBackoffHasPassed() {
    final TenantSchemaCandidate failedTwice = candidate(V1, SchemaMigrationStatus.FAILED, 2, NOW.minusSeconds(59));
    assertFalse(failedTwice.isDue(NOW, this.policy));
    assertTrue(candidate(V1, SchemaMigrationStatus.FAILED, 2, NOW.minusSeconds(60)).isDue(NOW, this.policy));
  }

  @Test
  void theBackoffGrowsWithTheNumberOfFailedAttempts() {
    assertTrue(candidate(V1, SchemaMigrationStatus.FAILED, 1, NOW.minusSeconds(30)).isDue(NOW, this.policy));
    assertFalse(candidate(V1, SchemaMigrationStatus.FAILED, 3, NOW.minusSeconds(119)).isDue(NOW, this.policy));
    assertTrue(candidate(V1, SchemaMigrationStatus.FAILED, 3, NOW.minusSeconds(120)).isDue(NOW, this.policy));
  }

  @Test
  void aFailedTenantWithoutAnAttemptTimeIsDue() {
    assertTrue(candidate(V1, SchemaMigrationStatus.FAILED, 3, null).isDue(NOW, this.policy));
  }

  @Test
  void aTenantWithoutItsDatabaseRoleNeedsWorkEvenWhenTheSchemaIsCurrent() {
    final TenantSchemaCandidate noRole =
        new TenantSchemaCandidate("t-1", TARGET, V2, SchemaMigrationStatus.MIGRATED, 0, null, null, false);

    assertFalse(noRole.isBehind(V2));
    assertTrue(noRole.needsWork(V2));
  }

  @Test
  void aTenantThatIsCurrentAndHasItsRoleNeedsNothing() {
    assertFalse(candidate(V2, SchemaMigrationStatus.MIGRATED, 0, null).needsWork(V2));
  }

  @Test
  void aTenantBehindOnTheSchemaNeedsWorkWhateverItsRole() {
    assertTrue(candidate(V1, SchemaMigrationStatus.MIGRATED, 0, null).needsWork(V2));
  }

  private static TenantSchemaCandidate candidate(
      final SchemaVersion version, final SchemaMigrationStatus status, final int attempts, final Instant lastAttempt) {
    return new TenantSchemaCandidate("t-1", TARGET, version, status, attempts, null, lastAttempt, true);
  }
}
