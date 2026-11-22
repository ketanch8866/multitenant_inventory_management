package com.lirmo.multitenate.controlplane.tenant.infrastructure.access;

import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantCredentialVault;
import com.lirmo.multitenate.controlplane.tenant.domain.model.AccessOutcome;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantAccessTarget;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantDbCredentials;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantMigrationTarget;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantRoleName;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantSchemaCandidate;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantDatasourceProperties;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.schema.FlywayTenantSchemaAdapter;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.schema.JdbcTenantSchemaStateRepository;
import com.lirmo.multitenate.shared.crypto.AesGcmSecretCipher;
import com.lirmo.multitenate.shared.crypto.CryptoProperties;
import com.lirmo.multitenate.testsupport.PostgresTestSupport;
import com.lirmo.multitenate.testsupport.TenantFixtures;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Password rotation against a real PostgreSQL. The tests that matter most are the two that stop a rotation half way:
 * whatever state the process dies in, the next run must leave the tenant with a password that works.
 */
class TenantCredentialRotationIT {

  private static final String INVALID_PASSWORD = "28P01";
  private static final String KEY_ONE = randomKey();
  private static final String KEY_TWO = randomKey();
  private static final TenantDatasourceProperties ADMIN = new TenantDatasourceProperties(
      PostgresTestSupport.adminUsername(), PostgresTestSupport.adminPassword(), "org.postgresql.Driver", 5);
  private static final TenantAccessProperties PROPERTIES = new TenantAccessProperties(
      30, Duration.ofSeconds(30), Duration.ofSeconds(5), Duration.ofSeconds(60), 10);

  private final DataSource master = PostgresTestSupport.newDatabase("master");
  private final SecureRandomDbPasswordGenerator generator = new SecureRandomDbPasswordGenerator();
  private final String shardId;
  private final JdbcTenantCredentialRepository repository;
  private final TenantCredentialVault vault;
  private final PostgresTenantAccessAdapter access;

  TenantCredentialRotationIT() {
    Flyway.configure().dataSource(this.master).locations("classpath:db/migration/master").load().migrate();
    this.shardId = TenantFixtures.insertShard(this.master, PostgresTestSupport.host(), PostgresTestSupport.port());
    this.repository = new JdbcTenantCredentialRepository(this.master);
    this.vault = new TenantCredentialVault(this.repository,
        new AesGcmSecretCipher(new CryptoProperties("k1", KEY_ONE, null, null)), Clock.systemUTC());
    this.access = new PostgresTenantAccessAdapter(ADMIN, PROPERTIES, this.vault, this.generator);
  }

  @Test
  void rotationGivesTheRoleANewPasswordAndTheOldOneStopsWorking() throws Exception {
    final Tenant a = newTenant("ACTIVE");
    ensureReady(a);
    final TenantDbCredentials before = this.vault.find(a.id()).orElseThrow();

    assertInstanceOf(AccessOutcome.Ready.class, this.access.rotatePassword(target(a)));

    final TenantDbCredentials after = this.vault.find(a.id()).orElseThrow();
    assertEquals(before.user(), after.user());
    assertNotEquals(before.password(), after.password());
    try (Connection connection = connect(a, after.user(), after.password())) {
      assertTrue(connection.isValid(5));
    }
    final SQLException oldFails = assertThrows(SQLException.class, () -> connect(a, before.user(), before.password()));
    assertEquals(INVALID_PASSWORD, oldFails.getSQLState());
    assertFalse(this.vault.rotationPending(a.id()));
    assertNotNull(this.repository.find(a.id()).orElseThrow().rotatedAt());
  }

  @Test
  void aRotationLeavesOtherTenantsAlone() throws Exception {
    final Tenant a = newTenant("ACTIVE");
    final Tenant b = newTenant("ACTIVE");
    ensureReady(a);
    ensureReady(b);
    final TenantDbCredentials bBefore = this.vault.find(b.id()).orElseThrow();

    this.access.rotatePassword(target(a));

    assertEquals(bBefore.password(), this.vault.find(b.id()).orElseThrow().password());
    try (Connection connection = connect(b, bBefore.user(), bBefore.password())) {
      assertTrue(connection.isValid(5));
    }
  }

  @Test
  void aRotationThatDiedBeforeTheRoleChangedIsFinishedByTheNextEnsure() throws Exception {
    final Tenant a = newTenant("ACTIVE");
    ensureReady(a);
    final TenantDbCredentials before = this.vault.find(a.id()).orElseThrow();
    final String pending = this.generator.next();

    this.vault.beginRotation(a.id(), pending);

    assertTrue(this.vault.rotationPending(a.id()));
    try (Connection connection = connect(a, before.user(), before.password())) {
      assertTrue(connection.isValid(5));
    }

    ensureReady(a);

    assertFalse(this.vault.rotationPending(a.id()));
    assertEquals(pending, this.vault.find(a.id()).orElseThrow().password());
    try (Connection connection = connect(a, before.user(), pending)) {
      assertTrue(connection.isValid(5));
    }
    assertEquals(INVALID_PASSWORD,
        assertThrows(SQLException.class, () -> connect(a, before.user(), before.password())).getSQLState());
  }

  @Test
  void aRotationThatDiedAfterTheRoleChangedButBeforePromotionIsFinishedToo() throws Exception {
    final Tenant a = newTenant("ACTIVE");
    ensureReady(a);
    final TenantDbCredentials before = this.vault.find(a.id()).orElseThrow();
    final String pending = this.generator.next();
    this.vault.beginRotation(a.id(), pending);
    try (Connection admin = admin("postgres"); Statement statement = admin.createStatement()) {
      statement.execute("ALTER ROLE \"" + before.user() + "\" PASSWORD '" + pending + "'");
    }

    ensureReady(a);

    assertFalse(this.vault.rotationPending(a.id()));
    assertEquals(pending, this.vault.find(a.id()).orElseThrow().password());
    try (Connection connection = connect(a, before.user(), pending)) {
      assertTrue(connection.isValid(5));
    }
  }

  @Test
  void aTenantWithAPendingRotationIsNotReadyUntilItIsFinished() {
    final Tenant a = newTenant("ACTIVE");
    ensureReady(a);
    assertTrue(accessReady(a));

    this.vault.beginRotation(a.id(), this.generator.next());

    assertFalse(accessReady(a));
    ensureReady(a);
    assertTrue(accessReady(a));
  }

  @Test
  void aBusyDatabaseIsNotRotatedAndNothingChanges() throws Exception {
    final Tenant a = newTenant("ACTIVE");
    ensureReady(a);
    final TenantDbCredentials before = this.vault.find(a.id()).orElseThrow();

    try (Connection holder = admin(a.database()); Statement statement = holder.createStatement()) {
      statement.execute("SELECT pg_advisory_lock(" + FlywayTenantSchemaAdapter.ADVISORY_LOCK_KEY + ")");

      assertInstanceOf(AccessOutcome.LockedByAnotherInstance.class, this.access.rotatePassword(target(a)));
    }

    assertEquals(before.password(), this.vault.find(a.id()).orElseThrow().password());
    assertFalse(this.vault.rotationPending(a.id()));
  }

  @Test
  void onlyActiveTenantsWithOldPasswordsAndNoRotationUnderWayAreDue() {
    final Tenant a = newTenant("ACTIVE");
    final Tenant b = newTenant("ACTIVE");
    final Tenant suspended = newTenant("SUSPENDED");
    final Tenant midRotation = newTenant("ACTIVE");
    for (final Tenant tenant : List.of(a, b, suspended, midRotation)) {
      ensureReady(tenant);
    }
    ageThePassword(a, "2 days");
    this.vault.beginRotation(midRotation.id(), this.generator.next());
    final Instant tomorrow = Instant.now().plus(Duration.ofDays(1));

    final List<String> due = this.repository.findTenantIdsDueForRotation(tomorrow, 10);

    assertEquals(List.of(a.id(), b.id()), due);
    assertEquals(List.of(a.id()), this.repository.findTenantIdsDueForRotation(tomorrow, 1));
    assertEquals(List.of(a.id()), this.repository.findTenantIdsDueForRotation(Instant.now().minus(Duration.ofDays(1)), 10));
  }

  @Test
  void aRotationRestartsTheAgeOfAPassword() {
    final Tenant a = newTenant("ACTIVE");
    ensureReady(a);
    ageThePassword(a, "5 days");
    final Instant aDayAgo = Instant.now().minus(Duration.ofDays(1));
    assertEquals(List.of(a.id()), this.repository.findTenantIdsDueForRotation(aDayAgo, 10));

    this.access.rotatePassword(target(a));

    assertEquals(List.of(), this.repository.findTenantIdsDueForRotation(aDayAgo, 10));
  }

  @Test
  void rotatingWithANewKeyReEncryptsThePasswordWithIt() {
    final Tenant a = newTenant("ACTIVE");
    ensureReady(a);
    assertEquals("k1", this.repository.find(a.id()).orElseThrow().password().keyId());
    final TenantCredentialVault newKeyVault = new TenantCredentialVault(this.repository,
        new AesGcmSecretCipher(new CryptoProperties("k2", KEY_TWO, "k1", KEY_ONE)), Clock.systemUTC());
    assertTrue(newKeyVault.find(a.id()).isPresent(), "the new configuration still reads what the old key wrote");

    new PostgresTenantAccessAdapter(ADMIN, PROPERTIES, newKeyVault, this.generator).rotatePassword(target(a));

    assertEquals("k2", this.repository.find(a.id()).orElseThrow().password().keyId());
    final TenantCredentialVault onlyTheNewKey = new TenantCredentialVault(this.repository,
        new AesGcmSecretCipher(new CryptoProperties("k2", KEY_TWO, null, null)), Clock.systemUTC());
    assertEquals(newKeyVault.find(a.id()).orElseThrow().password(), onlyTheNewKey.find(a.id()).orElseThrow().password());
  }

  private Tenant newTenant(final String status) {
    final String database = PostgresTestSupport.createDatabase("tenant");
    Flyway.configure()
        .dataSource(PostgresTestSupport.urlOf(database), ADMIN.adminUsername(), ADMIN.adminPassword())
        .locations("classpath:db/migration/tenant")
        .load()
        .migrate();
    return new Tenant(TenantFixtures.insertTenant(this.master, this.shardId, database, status, false), database);
  }

  private void ensureReady(final Tenant tenant) {
    assertInstanceOf(AccessOutcome.Ready.class, this.access.ensureAccess(target(tenant)));
  }

  private boolean accessReady(final Tenant tenant) {
    return new JdbcTenantSchemaStateRepository(this.master).findActiveCandidates().stream()
        .filter(candidate -> candidate.tenantId().equals(tenant.id()))
        .map(TenantSchemaCandidate::accessReady)
        .findFirst()
        .orElseThrow();
  }

  private void ageThePassword(final Tenant tenant, final String interval) {
    JdbcClient.create(this.master)
        .sql("UPDATE tenant_db_credentials SET created_at = created_at - CAST(:interval AS INTERVAL) WHERE tenant_id = :id")
        .param("interval", interval)
        .param("id", tenant.id())
        .update();
  }

  private static TenantAccessTarget target(final Tenant tenant) {
    return new TenantAccessTarget(tenant.id(),
        new TenantMigrationTarget(PostgresTestSupport.host(), PostgresTestSupport.port(), tenant.database()));
  }

  private static Connection connect(final Tenant tenant, final String user, final String password) throws SQLException {
    return DriverManager.getConnection(PostgresTestSupport.urlOf(tenant.database()), user, password);
  }

  private static Connection admin(final String database) throws SQLException {
    return DriverManager.getConnection(PostgresTestSupport.urlOf(database), ADMIN.adminUsername(), ADMIN.adminPassword());
  }

  private static String randomKey() {
    final byte[] key = new byte[32];
    new SecureRandom().nextBytes(key);
    return Base64.getEncoder().encodeToString(key);
  }

  private record Tenant(String id, String database) {
  }
}
