package com.lirmo.multitenate.controlplane.tenant.infrastructure.access;

import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantCredentialVault;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.AccessOutcome;
import com.lirmo.multitenate.controlplane.tenant.domain.model.RemovalOutcome;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantAccessTarget;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantDbCredentials;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantMigrationTarget;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantRoleName;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.adapter.DriverManagerAdminConnectionFactory;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantDatasourceProperties;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.schema.FlywayTenantSchemaAdapter;
import com.lirmo.multitenate.shared.crypto.AesGcmSecretCipher;
import com.lirmo.multitenate.shared.crypto.CryptoProperties;
import com.lirmo.multitenate.testsupport.PostgresTestSupport;
import com.lirmo.multitenate.testsupport.TenantFixtures;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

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
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Removing the database and role of a tenant that failed for good, against a real PostgreSQL. What matters is what it
 * refuses to do: it never drops a database that holds data, never one it is not sure is a tenant's, and it does not
 * leave the lock it took behind.
 */
class PostgresTenantDatabaseRemoverIT {

  private static final TenantDatasourceProperties ADMIN = new TenantDatasourceProperties(
      PostgresTestSupport.adminUsername(), PostgresTestSupport.adminPassword(), "org.postgresql.Driver", 5);
  private static final TenantAccessProperties ACCESS = new TenantAccessProperties(
      30, Duration.ofSeconds(30), Duration.ofSeconds(5), Duration.ofSeconds(60), 10);

  private final DataSource master = PostgresTestSupport.newDatabase("master");
  private final DataSource maintenance =
      new DriverManagerDataSource(PostgresTestSupport.urlOf("postgres"), ADMIN.adminUsername(), ADMIN.adminPassword());
  private final String shardId;
  private final TenantCredentialVault vault;
  private final PostgresTenantAccessAdapter access;
  private final PostgresTenantDatabaseRemover remover =
      new PostgresTenantDatabaseRemover(new DriverManagerAdminConnectionFactory(ADMIN));

  PostgresTenantDatabaseRemoverIT() {
    Flyway.configure().dataSource(this.master).locations("classpath:db/migration/master").load().migrate();
    this.shardId = TenantFixtures.insertShard(this.master, PostgresTestSupport.host(), PostgresTestSupport.port());
    this.vault = new TenantCredentialVault(new JdbcTenantCredentialRepository(this.master),
        new AesGcmSecretCipher(new CryptoProperties("k1", randomKey(), null, null)), Clock.systemUTC());
    this.access = new PostgresTenantAccessAdapter(ADMIN, ACCESS, this.vault, new SecureRandomDbPasswordGenerator());
  }

  @Test
  void anEmptyDatabaseAndItsRoleAreRemoved() throws Exception {
    final Tenant a = newTenantWithDatabase();

    assertInstanceOf(RemovalOutcome.Removed.class, this.remover.removeIfUnused(target(a)));

    assertEquals(false, databaseExists(a.database()));
    assertEquals(false, roleExists(a.id()));
  }

  @Test
  void aDatabaseWithDataIsKeptAndTheOutcomeNamesTheTable() throws Exception {
    final Tenant a = newTenantWithDatabase();
    try (Connection connection = admin(a.database()); Statement statement = connection.createStatement()) {
      statement.execute("INSERT INTO categories (id, tenant_id, name, version, created_at, created_by, deleted) "
          + "VALUES ('c1', 't', 'Tools', 0, now(), 'it', FALSE)");
    }

    final RemovalOutcome outcome = this.remover.removeIfUnused(target(a));

    assertEquals(new RemovalOutcome.NotEmpty("categories"), outcome);
    assertTrue(databaseExists(a.database()));
    assertTrue(roleExists(a.id()));
  }

  @Test
  void aDatabaseThatWasNeverCreatedIsNothingToRemove() {
    final String database = opaqueName();
    final String id = TenantFixtures.insertTenant(this.master, this.shardId, database, "FAILED", false);

    assertInstanceOf(RemovalOutcome.Removed.class, this.remover.removeIfUnused(target(new Tenant(id, database))));

    assertEquals(false, databaseExists(database));
  }

  @Test
  void aBusyDatabaseIsLeftAlone() throws Exception {
    final Tenant a = newTenantWithDatabase();

    try (Connection holder = admin(a.database()); Statement statement = holder.createStatement()) {
      statement.execute("SELECT pg_advisory_lock(" + FlywayTenantSchemaAdapter.ADVISORY_LOCK_KEY + ")");

      assertInstanceOf(RemovalOutcome.LockedByAnotherInstance.class, this.remover.removeIfUnused(target(a)));
    }

    assertTrue(databaseExists(a.database()));
    assertTrue(roleExists(a.id()));
  }

  @Test
  void openConnectionsDoNotStopTheDatabaseBeingRemoved() throws Exception {
    final Tenant a = newTenantWithDatabase();
    final TenantDbCredentials credentials = this.vault.find(a.id()).orElseThrow();

    try (Connection open = DriverManager.getConnection(
        PostgresTestSupport.urlOf(a.database()), credentials.user(), credentials.password())) {
      assertTrue(open.isValid(5));

      assertInstanceOf(RemovalOutcome.Removed.class, this.remover.removeIfUnused(target(a)));
    }

    assertEquals(false, databaseExists(a.database()));
  }

  @Test
  void otherTenantsAreUntouched() throws Exception {
    final Tenant a = newTenantWithDatabase();
    final Tenant b = newTenantWithDatabase();

    this.remover.removeIfUnused(target(a));

    assertTrue(databaseExists(b.database()));
    assertTrue(roleExists(b.id()));
  }

  @Test
  void itCannotBeAimedAtAnythingButATenantDatabase() {
    final TenantAccessTarget aimedAtTheMaintenanceDatabase = new TenantAccessTarget("t1",
        new TenantMigrationTarget(PostgresTestSupport.host(), PostgresTestSupport.port(), "postgres"));

    assertThrows(TenantDomainException.class, () -> this.remover.removeIfUnused(aimedAtTheMaintenanceDatabase));

    assertTrue(databaseExists("postgres"));
  }

  @Test
  void theLockIsReleasedEvenWhenTheLookFindsData() throws Exception {
    final Tenant a = newTenantWithDatabase();
    try (Connection connection = admin(a.database()); Statement statement = connection.createStatement()) {
      statement.execute("INSERT INTO categories (id, tenant_id, name, version, created_at, created_by, deleted) "
          + "VALUES ('c1', 't', 'Tools', 0, now(), 'it', FALSE)");
    }
    this.remover.removeIfUnused(target(a));

    try (Connection other = admin(a.database());
         PreparedStatement statement = other.prepareStatement("SELECT pg_try_advisory_lock(?)")) {
      statement.setLong(1, FlywayTenantSchemaAdapter.ADVISORY_LOCK_KEY);
      try (ResultSet result = statement.executeQuery()) {
        result.next();
        assertTrue(result.getBoolean(1), "nobody may be left holding the migration lock");
      }
    }
  }

  private Tenant newTenantWithDatabase() throws SQLException {
    final String database = opaqueName();
    try (Connection connection = admin("postgres"); Statement statement = connection.createStatement()) {
      statement.execute("CREATE DATABASE " + database);
    }
    Flyway.configure()
        .dataSource(PostgresTestSupport.urlOf(database), ADMIN.adminUsername(), ADMIN.adminPassword())
        .locations("classpath:db/migration/tenant")
        .load()
        .migrate();
    final Tenant tenant = new Tenant(TenantFixtures.insertTenant(this.master, this.shardId, database, "FAILED", false), database);
    assertInstanceOf(AccessOutcome.Ready.class, this.access.ensureAccess(target(tenant)));
    return tenant;
  }

  private static TenantAccessTarget target(final Tenant tenant) {
    return new TenantAccessTarget(tenant.id(),
        new TenantMigrationTarget(PostgresTestSupport.host(), PostgresTestSupport.port(), tenant.database()));
  }

  private static String opaqueName() {
    return "tenant_" + UUID.randomUUID().toString().replace("-", "");
  }

  private boolean databaseExists(final String name) {
    return JdbcClient.create(this.maintenance).sql("SELECT count(*) FROM pg_database WHERE datname = :name")
        .param("name", name).query(Integer.class).single() == 1;
  }

  private boolean roleExists(final String tenantId) {
    return JdbcClient.create(this.maintenance).sql("SELECT count(*) FROM pg_roles WHERE rolname = :name")
        .param("name", TenantRoleName.forTenant(tenantId).value()).query(Integer.class).single() == 1;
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
