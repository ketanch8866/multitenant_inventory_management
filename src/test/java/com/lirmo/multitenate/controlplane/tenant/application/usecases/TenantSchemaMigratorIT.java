package com.lirmo.multitenate.controlplane.tenant.application.usecases;

import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantCredentialVault;
import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantSchemaGate;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantSchemaMigrationException;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantSchemaOutdatedException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.*;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantSchemaPort;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.access.JdbcTenantCredentialRepository;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.access.PostgresTenantAccessAdapter;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.access.SecureRandomDbPasswordGenerator;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.access.TenantAccessProperties;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantDatasourceProperties;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.schema.*;
import com.lirmo.multitenate.shared.crypto.AesGcmSecretCipher;
import com.lirmo.multitenate.shared.crypto.CryptoProperties;
import com.lirmo.multitenate.testsupport.MutableClock;
import com.lirmo.multitenate.testsupport.PostgresTestSupport;
import com.lirmo.multitenate.testsupport.TenantFixtures;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.security.SecureRandom;
import java.sql.*;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Real PostgreSQL, real Flyway, real advisory locks. Every test builds its own master database and its own tenant
 * databases, all created at V1 like the tenants that exist today. {@code db/it-migrations/V1000__it_dummy.sql} (test
 * classpath only) plays the part of a migration that comes after the real ones.
 */
class TenantSchemaMigratorIT {

  private static final SchemaVersion LATEST = SchemaVersion.of("1000");
  private static final List<String> LOCATIONS = List.of("classpath:db/migration/tenant", "classpath:db/it-migrations");
  private static final SchemaMigrationPolicy POLICY =
      new SchemaMigrationPolicy(4, Duration.ofSeconds(30), Duration.ofHours(1), Duration.ofSeconds(30));
  private static final TenantSchemaProperties PROPERTIES = new TenantSchemaProperties(
      LOCATIONS, false, 4, Duration.ofSeconds(30), Duration.ofHours(1), Duration.ofSeconds(30), 10);
  private static final TenantDatasourceProperties ADMIN = new TenantDatasourceProperties(
      PostgresTestSupport.adminUsername(), PostgresTestSupport.adminPassword(), "org.postgresql.Driver", 5);
  private static final TenantAccessProperties ACCESS_PROPERTIES = new TenantAccessProperties(
      30, Duration.ofSeconds(30), Duration.ofSeconds(5), Duration.ofSeconds(60), 10);
  private static final AesGcmSecretCipher CIPHER = new AesGcmSecretCipher(new CryptoProperties("k1", randomKey(), null, null));

  private static TenantSchemaMigrator migrator(final World world) {
    return migrator(world, Clock.systemUTC());
  }

  private static TenantSchemaMigrator migrator(final World world, final Clock clock) {
    return new TenantSchemaMigrator(
        world.states,
        new FlywayTenantSchemaAdapter(ADMIN, PROPERTIES),
        world.access,
        new ClasspathRequiredSchemaVersionProvider(PROPERTIES),
        new MicrometerSchemaMigrationMetrics(new SimpleMeterRegistry()),
        POLICY,
        clock);
  }

  private static TenantSchemaCandidate candidate(final World world, final String tenantId) {
    return world.states.findActiveCandidates().stream()
        .filter(candidate -> candidate.tenantId().equals(tenantId))
        .findFirst()
        .orElseThrow();
  }

  private static String randomKey() {
    final byte[] key = new byte[32];
    new SecureRandom().nextBytes(key);
    return Base64.getEncoder().encodeToString(key);
  }

  private static int appliedDummy(final String database) throws SQLException {
    return count(database, "SELECT count(*) FROM flyway_schema_history WHERE version = '1000' AND success");
  }

  private static boolean hasDummyTable(final String database) throws SQLException {
    return count(database, "SELECT count(*) FROM information_schema.tables WHERE table_name = 'it_dummy'") == 1;
  }

  private static int count(final String database, final String sql) throws SQLException {
    try (Connection connection = DriverManager.getConnection(
        PostgresTestSupport.urlOf(database), ADMIN.adminUsername(), ADMIN.adminPassword());
         PreparedStatement statement = connection.prepareStatement(sql);
         ResultSet result = statement.executeQuery()) {
      result.next();
      return result.getInt(1);
    }
  }

  private static void awaitUntil(final BooleanSupplier condition) throws InterruptedException {
    final long deadline = System.nanoTime() + Duration.ofSeconds(60).toNanos();
    while (!condition.getAsBoolean()) {
      if (System.nanoTime() > deadline) {
        throw new AssertionError("condition not met within 60 seconds");
      }
      Thread.sleep(20);
    }
  }

  @Test
  void migratesEveryTenantThatIsBehindInParallelAndThenHasNothingLeftToDo() throws Exception {
    final World world = new World(20);
    final TenantSchemaMigrator migrator = migrator(world);

    final MigrationReport first = migrator.migratePending();

    assertEquals(20, first.due());
    assertEquals(20, first.migrated());
    assertEquals(0, first.failed());
    for (final String database : world.databases) {
      assertEquals(1, appliedDummy(database));
      assertTrue(hasDummyTable(database));
    }
    for (final String tenantId : world.tenantIds) {
      assertEquals(Optional.of(LATEST), world.states.findVersion(tenantId));
    }
    assertEquals(0, migrator.migratePending().due());
    assertTrue(world.states.findActiveCandidates().stream().allMatch(TenantSchemaCandidate::accessReady),
        "every migrated tenant must also have its database role");
  }

  @Test
  void aTenantAlreadyAtTheRequiredVersionButWithoutARoleGetsOneOnTheNextRun() {
    final World world = new World(2);
    migrator(world).migratePending();
    JdbcClient.create(world.master).sql("DELETE FROM tenant_db_credentials WHERE tenant_id = :id")
        .param("id", world.tenantIds.get(0)).update();
    assertEquals(1, world.states.findActiveCandidates().stream().filter(c -> !c.accessReady()).count());

    final MigrationReport report = migrator(world).migratePending();

    assertEquals(1, report.due());
    assertEquals(1, report.migrated());
    assertTrue(world.states.findActiveCandidates().stream().allMatch(TenantSchemaCandidate::accessReady));
  }

  @Test
  void twoInstancesRunningAtOnceMigrateEachTenantExactlyOnce() throws Exception {
    final World world = new World(20);
    final TenantSchemaMigrator first = migrator(world);
    final TenantSchemaMigrator second = migrator(world);
    final CountDownLatch go = new CountDownLatch(1);

    try (ExecutorService instances = Executors.newFixedThreadPool(2)) {
      final Future<MigrationReport> a = instances.submit(() -> {
        go.await();
        return first.migratePending();
      });
      final Future<MigrationReport> b = instances.submit(() -> {
        go.await();
        return second.migratePending();
      });
      go.countDown();
      assertEquals(0, a.get(3, TimeUnit.MINUTES).failed());
      assertEquals(0, b.get(3, TimeUnit.MINUTES).failed());
    }

    for (final String database : world.databases) {
      assertEquals(1, appliedDummy(database), "The extra migration must be applied exactly once in " + database);
    }
    for (final String tenantId : world.tenantIds) {
      assertEquals(Optional.of(LATEST), world.states.findVersion(tenantId));
    }
    assertEquals(0, migrator(world).migratePending().due());
  }

  @Test
  void aTenantWhoseDatabaseIsBusyIsSkippedNotFailedAndPickedUpOnceItIsFree() throws Exception {
    final World world = new World(5);
    final String busyDatabase = world.databases.get(2);
    final String busyTenant = world.tenantIds.get(2);

    try (Connection holder = DriverManager.getConnection(
        PostgresTestSupport.urlOf(busyDatabase), ADMIN.adminUsername(), ADMIN.adminPassword());
         Statement statement = holder.createStatement()) {
      statement.execute("SELECT pg_advisory_lock(" + FlywayTenantSchemaAdapter.ADVISORY_LOCK_KEY + ")");

      final MigrationReport during = migrator(world).migratePending();

      assertEquals(4, during.migrated());
      assertEquals(1, during.skippedLocked());
      assertEquals(0, during.failed());
      assertEquals(0, appliedDummy(busyDatabase));
      assertEquals(Optional.empty(), world.states.findVersion(busyTenant));
    }

    final MigrationReport after = migrator(world).migratePending();

    assertEquals(1, after.migrated());
    assertEquals(1, appliedDummy(busyDatabase));
  }

  @Test
  void aRunInterruptedHalfwayLeavesNothingBehindAndTheNextRunConvergesAllTenants() throws Exception {
    final World world = new World(20);
    final TenantSchemaPort real = new FlywayTenantSchemaAdapter(ADMIN, PROPERTIES);
    final AtomicInteger calls = new AtomicInteger();
    final AtomicInteger blocked = new AtomicInteger();
    final CountDownLatch firstEightDone = new CountDownLatch(8);
    final TenantSchemaPort dyingHalfway = target -> {
      if (calls.incrementAndGet() <= 8) {
        final MigrationOutcome outcome = real.migrate(target);
        firstEightDone.countDown();
        return outcome;
      }
      blocked.incrementAndGet();
      try {
        firstEightDone.await();
        Thread.sleep(Long.MAX_VALUE);
      } catch (final InterruptedException e) {
        throw new TenantSchemaMigrationException("interrupted while migrating", e);
      }
      return new MigrationOutcome.LockedByAnotherInstance();
    };
    final TenantSchemaMigrator dying = new TenantSchemaMigrator(
        world.states, dyingHalfway, world.access, new ClasspathRequiredSchemaVersionProvider(PROPERTIES),
        new MicrometerSchemaMigrationMetrics(new SimpleMeterRegistry()), POLICY, Clock.systemUTC());
    final AtomicReference<MigrationReport> report = new AtomicReference<>();
    final Thread runner = new Thread(() -> report.set(dying.migratePending()));

    runner.start();
    awaitUntil(() -> blocked.get() >= 4);
    runner.interrupt();
    runner.join(60_000);

    assertFalse(runner.isAlive(), "the run did not stop when interrupted");
    assertEquals(8, report.get().migrated());
    assertEquals(0, report.get().failed());
    assertEquals(12, report.get().notReached());
    assertTrue(world.states.findActiveCandidates().stream().noneMatch(c -> c.status() == SchemaMigrationStatus.FAILED));

    final MigrationReport restarted = migrator(world).migratePending();

    assertEquals(12, restarted.migrated());
    for (final String database : world.databases) {
      assertEquals(1, appliedDummy(database));
    }
  }

  @Test
  void aTenantWhoseDatabaseIsMissingFailsAloneAndWaitsOutItsBackoff() {
    final World world = new World(3);
    final String brokenTenant = world.addTenantWithoutDatabase();
    final MutableClock clock = new MutableClock(Instant.now());
    final TenantSchemaMigrator migrator = migrator(world, clock);

    final MigrationReport first = migrator.migratePending();

    assertEquals(3, first.migrated());
    assertEquals(1, first.failed());
    final TenantSchemaCandidate broken = candidate(world, brokenTenant);
    assertEquals(SchemaMigrationStatus.FAILED, broken.status());
    assertEquals(1, broken.attempts());
    assertFalse(broken.lastError().isBlank());

    assertEquals(0, migrator.migratePending().due());
    clock.advance(Duration.ofSeconds(31));
    final MigrationReport retry = migrator.migratePending();
    assertEquals(1, retry.due());
    assertEquals(1, retry.failed());
    assertEquals(2, candidate(world, brokenTenant).attempts());
  }

  @Test
  void onlyActiveTenantsThatAreNotDeletedAreCandidates() {
    final World world = new World(1);
    world.addTenant("SUSPENDED", false);
    world.addTenant("ACTIVE", true);

    final List<TenantSchemaCandidate> candidates = world.states.findActiveCandidates();

    assertEquals(1, candidates.size());
    assertEquals(world.tenantIds.get(0), candidates.get(0).tenantId());
  }

  @Test
  void theGateOpensForATenantOnlyAfterItsDatabaseIsMigrated() {
    final World world = new World(1);
    final String tenantId = world.tenantIds.get(0);
    final TenantSchemaGate gate =
        new TenantSchemaGate(world.states, new ClasspathRequiredSchemaVersionProvider(PROPERTIES), POLICY);

    assertThrows(TenantSchemaOutdatedException.class, () -> gate.requireCurrent(tenantId));
    migrator(world).migratePending();

    assertDoesNotThrow(() -> gate.requireCurrent(tenantId));
  }

  @Test
  void provisioningCanMigrateABrandNewDatabaseAndRecordItsVersion() throws Exception {
    final World world = new World(0);
    final String database = PostgresTestSupport.createDatabase("tenant");
    final String tenantId = TenantFixtures.insertTenant(world.master, world.shardId, database, "PROVISIONING", false);

    final MigrationOutcome outcome = migrator(world).migrateOne(
        tenantId, new TenantMigrationTarget(PostgresTestSupport.host(), PostgresTestSupport.port(), database));

    assertEquals(LATEST, assertInstanceOf(MigrationOutcome.Migrated.class, outcome).version());
    assertEquals(Optional.of(LATEST), world.states.findVersion(tenantId));
    assertTrue(hasDummyTable(database));
    assertEquals(1, appliedDummy(database));
  }

  /**
   * A master database with a shard and N active tenants whose databases sit at V1, the way today's tenants do.
   */
  private static final class World {

    private final DataSource master = PostgresTestSupport.newDatabase("master");
    private final String shardId;
    private final JdbcTenantSchemaStateRepository states;
    private final PostgresTenantAccessAdapter access;
    private final List<String> tenantIds = new ArrayList<>();
    private final List<String> databases = new ArrayList<>();

    World(final int tenants) {
      Flyway.configure().dataSource(this.master).locations("classpath:db/migration/master").load().migrate();
      this.shardId = TenantFixtures.insertShard(this.master, PostgresTestSupport.host(), PostgresTestSupport.port());
      this.states = new JdbcTenantSchemaStateRepository(this.master);
      this.access = new PostgresTenantAccessAdapter(ADMIN, ACCESS_PROPERTIES,
          new TenantCredentialVault(new JdbcTenantCredentialRepository(this.master), CIPHER, Clock.systemUTC()),
          new SecureRandomDbPasswordGenerator());
      for (int i = 0; i < tenants; i++) {
        addTenant("ACTIVE", false);
      }
    }

    String addTenant(final String status, final boolean deleted) {
      final String database = PostgresTestSupport.createDatabase("tenant");
      Flyway.configure()
          .dataSource(PostgresTestSupport.urlOf(database), ADMIN.adminUsername(), ADMIN.adminPassword())
          .locations("classpath:db/migration/tenant")
          .target("1")
          .load()
          .migrate();
      return register(database, status, deleted);
    }

    String addTenantWithoutDatabase() {
      return register("it_missing_" + System.nanoTime(), "ACTIVE", false);
    }

    private String register(final String database, final String status, final boolean deleted) {
      final String tenantId = TenantFixtures.insertTenant(this.master, this.shardId, database, status, deleted);
      this.tenantIds.add(tenantId);
      this.databases.add(database);
      return tenantId;
    }
  }
}
