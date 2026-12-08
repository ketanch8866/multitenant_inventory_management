package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantCredentialVault;
import com.lirmo.multitenate.controlplane.tenant.domain.model.AccessOutcome;
import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantAccessTarget;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantMigrationTarget;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.access.JdbcTenantCredentialRepository;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.access.PostgresTenantAccessAdapter;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.access.SecureRandomDbPasswordGenerator;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.access.TenantAccessProperties;
import com.lirmo.multitenate.shared.crypto.AesGcmSecretCipher;
import com.lirmo.multitenate.shared.crypto.CryptoProperties;
import com.lirmo.multitenate.testsupport.PostgresTestSupport;
import com.lirmo.multitenate.testsupport.RecordingPoolMetrics;
import com.lirmo.multitenate.testsupport.TenantFixtures;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Real pools against a real PostgreSQL with a tight budget: pools that no longer fit are really closed, so the number of
 * connections the server itself sees stays within the budget however many tenants take turns.
 */
class TenantPoolBudgetIT {

  private static final TenantDatasourceProperties ADMIN = new TenantDatasourceProperties(
      PostgresTestSupport.adminUsername(), PostgresTestSupport.adminPassword(), "org.postgresql.Driver", 2);
  private static final TenantAccessProperties ACCESS = new TenantAccessProperties(
      30, Duration.ofSeconds(30), Duration.ofSeconds(5), Duration.ofSeconds(60), 10);
  private static final TenantPoolProperties POOL = new TenantPoolProperties("org.postgresql.Driver", 2);
  /** Four connections per server and two per tenant: two tenants' pools fit. */
  private static final TenantPoolCacheProperties CACHE = new TenantPoolCacheProperties(Duration.ofMinutes(10), 4, 0);

  private final DataSource master = PostgresTestSupport.newDatabase("master");
  private final String shardId;
  private final TenantCredentialVault vault;
  private final PostgresTenantAccessAdapter access;
  private final TenantPoolManager pools = new TenantPoolManager(POOL, CACHE, new HikariPoolFactory(POOL, CACHE),
      new RecordingPoolMetrics(), Clock.systemUTC(), Runnable::run);
  private final List<Tenant> tenants = new ArrayList<>();

  TenantPoolBudgetIT() {
    Flyway.configure().dataSource(this.master).locations("classpath:db/migration/master").load().migrate();
    this.shardId = TenantFixtures.insertShard(this.master, PostgresTestSupport.host(), PostgresTestSupport.port());
    this.vault = new TenantCredentialVault(new JdbcTenantCredentialRepository(this.master),
        new AesGcmSecretCipher(new CryptoProperties("k1", randomKey(), null, null)), Clock.systemUTC());
    this.access = new PostgresTenantAccessAdapter(ADMIN, ACCESS, this.vault, new SecureRandomDbPasswordGenerator());
  }

  @AfterEach
  void closeThePools() {
    this.tenants.forEach(tenant -> this.pools.evict(tenant.id()));
  }

  @Test
  void aThirdTenantOnTheSameServerPushesOutTheLeastRecentlyUsedPoolAndItIsReallyClosed() throws Exception {
    final Tenant a = readyTenant();
    final Tenant b = readyTenant();
    final Tenant c = readyTenant();

    final TenantPool first = use(a);
    use(b);
    use(c);

    assertTrue(first.isClosed());
    assertEquals(2, this.pools.openPools());
    awaitConnectionsAtMost(4);
  }

  @Test
  void aTenantWhosePoolWasPushedOutIsServedAgainFromANewOne() throws Exception {
    final Tenant a = readyTenant();
    final Tenant b = readyTenant();
    final Tenant c = readyTenant();
    final TenantPool first = use(a);
    use(b);
    use(c);

    final TenantPool again = use(a);

    assertNotSame(first, again);
    assertFalse(again.isClosed());
    assertEquals(2, this.pools.openPools());
  }

  @Test
  void theNumberOfConnectionsStaysWithinTheBudgetWhileTenantsTakeTurns() throws Exception {
    final List<Tenant> three = List.of(readyTenant(), readyTenant(), readyTenant());

    for (int turn = 0; turn < 30; turn++) {
      use(three.get(turn % 3));
      assertTrue(this.pools.openPools() <= 2);
    }

    awaitConnectionsAtMost(4);
  }

  private TenantPool use(final Tenant tenant) throws SQLException {
    final TenantPool pool = this.pools.pool(tenant.id(), () -> connectionInfo(tenant));
    try (Connection connection = pool.getConnection()) {
      assertTrue(connection.isValid(5));
    }
    return pool;
  }

  /** What the server itself sees: the connections its tenant databases hold open for the request path. */
  private int connectionsOfTheTenantDatabases() throws SQLException {
    try (Connection admin = DriverManager.getConnection(
             PostgresTestSupport.urlOf("postgres"), ADMIN.adminUsername(), ADMIN.adminPassword());
         PreparedStatement statement = admin.prepareStatement("SELECT count(*) FROM pg_stat_activity "
             + "WHERE application_name = 'multitenate-data' AND datname::text = ANY (?)")) {
      statement.setArray(1, admin.createArrayOf("text", this.tenants.stream().map(Tenant::database).toArray()));
      try (ResultSet row = statement.executeQuery()) {
        row.next();
        return row.getInt(1);
      }
    }
  }

  private void awaitConnectionsAtMost(final int limit) throws Exception {
    final long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
    int seen = connectionsOfTheTenantDatabases();
    while (seen > limit && System.nanoTime() < deadline) {
      Thread.sleep(50);
      seen = connectionsOfTheTenantDatabases();
    }
    assertTrue(seen <= limit);
  }

  private Tenant readyTenant() throws SQLException {
    final String database = "tenant_pool_it_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    try (Connection admin = DriverManager.getConnection(
             PostgresTestSupport.urlOf("postgres"), ADMIN.adminUsername(), ADMIN.adminPassword());
         Statement statement = admin.createStatement()) {
      statement.execute("CREATE DATABASE " + database);
    }
    Flyway.configure()
        .dataSource(PostgresTestSupport.urlOf(database), ADMIN.adminUsername(), ADMIN.adminPassword())
        .locations("classpath:db/migration/tenant")
        .load()
        .migrate();
    final Tenant tenant = new Tenant(TenantFixtures.insertTenant(this.master, this.shardId, database, "ACTIVE", false), database);
    this.tenants.add(tenant);
    assertInstanceOf(AccessOutcome.Ready.class, this.access.ensureAccess(target(tenant)));
    return tenant;
  }

  private TenantConnectionInfo connectionInfo(final Tenant tenant) {
    return new TenantConnectionInfo(PostgresTestSupport.host(), PostgresTestSupport.port(),
        DbName.ofRaw(tenant.database()), this.vault.find(tenant.id()).orElseThrow());
  }

  private static TenantAccessTarget target(final Tenant tenant) {
    return new TenantAccessTarget(tenant.id(),
        new TenantMigrationTarget(PostgresTestSupport.host(), PostgresTestSupport.port(), tenant.database()));
  }

  private static String randomKey() {
    final byte[] key = new byte[32];
    new SecureRandom().nextBytes(key);
    return Base64.getEncoder().encodeToString(key);
  }

  private record Tenant(String id, String database) {
  }
}
