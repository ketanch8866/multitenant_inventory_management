package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantCredentialVault;
import com.lirmo.multitenate.controlplane.tenant.domain.model.AccessOutcome;
import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantAccessTarget;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantMigrationTarget;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantRoleName;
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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The request path's connection pool, built the way production builds it, against a real PostgreSQL: it logs in as the
 * tenant's own role, says who it is in pg_stat_activity, and cannot change structure.
 */
class TenantPoolAsRoleIT {

  private static final TenantDatasourceProperties ADMIN = new TenantDatasourceProperties(
      PostgresTestSupport.adminUsername(), PostgresTestSupport.adminPassword(), "org.postgresql.Driver", 5);
  private static final TenantAccessProperties ACCESS = new TenantAccessProperties(
      30, Duration.ofSeconds(30), Duration.ofSeconds(5), Duration.ofSeconds(60), 10);

  private final DataSource master = PostgresTestSupport.newDatabase("master");
  private final String shardId;
  private final TenantCredentialVault vault;
  private final PostgresTenantAccessAdapter access;
  private static final TenantPoolProperties POOL = new TenantPoolProperties("org.postgresql.Driver", 3);
  private static final TenantPoolCacheProperties CACHE = new TenantPoolCacheProperties(Duration.ofMinutes(10), 150, 0);
  private final TenantPoolManager pools = new TenantPoolManager(POOL, CACHE, new HikariPoolFactory(POOL, CACHE),
      new RecordingPoolMetrics(), Clock.systemUTC(), Runnable::run);
  private final List<String> tenantIds = new ArrayList<>();

  TenantPoolAsRoleIT() {
    Flyway.configure().dataSource(this.master).locations("classpath:db/migration/master").load().migrate();
    this.shardId = TenantFixtures.insertShard(this.master, PostgresTestSupport.host(), PostgresTestSupport.port());
    this.vault = new TenantCredentialVault(new JdbcTenantCredentialRepository(this.master),
        new AesGcmSecretCipher(new CryptoProperties("k1", randomKey(), null, null)), Clock.systemUTC());
    this.access = new PostgresTenantAccessAdapter(ADMIN, ACCESS, this.vault, new SecureRandomDbPasswordGenerator());
  }

  @AfterEach
  void closeThePools() {
    this.tenantIds.forEach(this.pools::evict);
  }

  @Test
  void thePoolLogsInAsTheTenantRoleAndLabelsItsConnectionsForTheDba() throws Exception {
    final Tenant a = readyTenant();

    final TenantPool pool = this.pools.pool(a.id(), () -> connectionInfo(a));

    try (Connection connection = pool.getConnection();
         Statement statement = connection.createStatement();
         ResultSet row = statement.executeQuery("SELECT current_user, current_setting('application_name')")) {
      assertTrue(row.next());
      assertEquals(TenantRoleName.forTenant(a.id()).value(), row.getString(1));
      assertEquals("multitenate-data", row.getString(2));
    }
  }

  @Test
  void thePoolCannotChangeTheStructureOfItsDatabase() throws Exception {
    final Tenant a = readyTenant();
    final TenantPool pool = this.pools.pool(a.id(), () -> connectionInfo(a));

    try (Connection connection = pool.getConnection(); Statement statement = connection.createStatement()) {
      final SQLException refused = assertThrows(SQLException.class, () -> statement.execute("CREATE TABLE evil (id INT)"));
      assertEquals("42501", refused.getSQLState());
    }
  }

  @Test
  void afterARotationAndAnEvictionTheNextPoolUsesTheNewPassword() throws Exception {
    final Tenant a = readyTenant();
    final TenantPool first = this.pools.pool(a.id(), () -> connectionInfo(a));
    try (Connection connection = first.getConnection()) {
      assertTrue(connection.isValid(5));
    }

    assertInstanceOf(AccessOutcome.Ready.class, this.access.rotatePassword(target(a)));
    this.pools.evict(a.id());

    assertThrows(SQLException.class, () -> first.getConnection());
    final TenantPool second = this.pools.pool(a.id(), () -> connectionInfo(a));
    try (Connection connection = second.getConnection()) {
      assertTrue(connection.isValid(5));
    }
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
    this.tenantIds.add(tenant.id());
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
