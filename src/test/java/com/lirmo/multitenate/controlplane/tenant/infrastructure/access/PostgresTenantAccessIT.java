package com.lirmo.multitenate.controlplane.tenant.infrastructure.access;

import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantCredentialVault;
import com.lirmo.multitenate.controlplane.tenant.domain.model.AccessOutcome;
import com.lirmo.multitenate.controlplane.tenant.domain.model.StoredCredentials;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantAccessTarget;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantDbCredentials;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantMigrationTarget;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantRoleName;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantDatasourceProperties;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.schema.FlywayTenantSchemaAdapter;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovementType;
import com.lirmo.multitenate.dataplane.stockMovement.infrastructure.adapter.JdbcStockLevelRepository;
import com.lirmo.multitenate.dataplane.stockMovement.infrastructure.adapter.JdbcStockMovementAppender;
import com.lirmo.multitenate.shared.crypto.AesGcmSecretCipher;
import com.lirmo.multitenate.shared.crypto.CryptoProperties;
import com.lirmo.multitenate.shared.crypto.SecretCryptoException;
import com.lirmo.multitenate.shared.id.UuidV7Generator;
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
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The tenant role against a real PostgreSQL, with real tenant databases migrated by Flyway. What each test proves is
 * what a tenant's credentials can and cannot do if they leak, or if a query goes wrong.
 */
class PostgresTenantAccessIT {

  private static final String INSUFFICIENT_PRIVILEGE = "42501";
  private static final String INVALID_PASSWORD = "28P01";
  private static final TenantDatasourceProperties ADMIN = new TenantDatasourceProperties(
      PostgresTestSupport.adminUsername(), PostgresTestSupport.adminPassword(), "org.postgresql.Driver", 5);
  private static final TenantAccessProperties PROPERTIES = new TenantAccessProperties(
      30, Duration.ofSeconds(30), Duration.ofSeconds(5), Duration.ofSeconds(60), 10);
  private static final AesGcmSecretCipher CIPHER =
      new AesGcmSecretCipher(new CryptoProperties("k1", randomKey(), null, null));

  private final DataSource master = PostgresTestSupport.newDatabase("master");
  private final String shardId;
  private final TenantCredentialVault vault;
  private final PostgresTenantAccessAdapter access;

  PostgresTenantAccessIT() {
    Flyway.configure().dataSource(this.master).locations("classpath:db/migration/master").load().migrate();
    this.shardId = TenantFixtures.insertShard(this.master, PostgresTestSupport.host(), PostgresTestSupport.port());
    this.vault = new TenantCredentialVault(new JdbcTenantCredentialRepository(this.master), CIPHER, Clock.systemUTC());
    this.access = new PostgresTenantAccessAdapter(ADMIN, PROPERTIES, this.vault, new SecureRandomDbPasswordGenerator());
  }

  @Test
  void aTenantRoleCanChangeRowsInItsOwnTablesButNeverTheirStructure() throws Exception {
    final Tenant a = newTenant();
    ensureReady(a);

    try (Connection role = asRole(a, a.database());
         Statement statement = role.createStatement()) {
      statement.execute("INSERT INTO categories (id, tenant_id, name, version, created_at, created_by, deleted) "
          + "VALUES ('c1', 't', 'Tools', 0, now(), 'it', FALSE)");
      statement.execute("UPDATE categories SET name = 'Hardware' WHERE id = 'c1'");
      try (ResultSet rows = statement.executeQuery("SELECT name FROM categories WHERE id = 'c1'")) {
        assertTrue(rows.next());
        assertEquals("Hardware", rows.getString(1));
      }
      statement.execute("DELETE FROM categories WHERE id = 'c1'");

      for (final String structural : List.of(
          "CREATE TABLE evil (id INT)", "DROP TABLE categories", "TRUNCATE categories",
          "ALTER TABLE categories ADD COLUMN evil INT", "CREATE INDEX evil_idx ON categories (name)",
          "CREATE ROLE evil", "CREATE DATABASE evil")) {
        assertEquals(INSUFFICIENT_PRIVILEGE, stateOf(role, structural), "must be refused: " + structural);
      }
    }
  }

  @Test
  void aTenantRoleCannotEvenConnectToAnotherTenantsDatabase() throws Exception {
    final Tenant a = newTenant();
    final Tenant b = newTenant();
    ensureReady(a);
    ensureReady(b);
    final TenantDbCredentials aCredentials = this.vault.find(a.id()).orElseThrow();

    final SQLException refused = assertThrows(SQLException.class, () -> DriverManager.getConnection(
        PostgresTestSupport.urlOf(b.database()), aCredentials.user(), aCredentials.password()));

    assertEquals(INSUFFICIENT_PRIVILEGE, refused.getSQLState());
    try (Connection own = asRole(a, a.database())) {
      assertTrue(own.isValid(5));
    }
  }

  @Test
  void theRoleCarriesTheConfiguredLimitsAndTimeouts() throws Exception {
    final Tenant a = newTenant();
    ensureReady(a);

    try (Connection role = asRole(a, a.database())) {
      assertEquals(30_000, setting(role, "statement_timeout"));
      assertEquals(5_000, setting(role, "lock_timeout"));
      assertEquals(60_000, setting(role, "idle_in_transaction_session_timeout"));
    }
    try (Connection admin = admin("postgres");
         PreparedStatement statement = admin.prepareStatement(
             "SELECT rolconnlimit, rolsuper, rolcreatedb, rolcreaterole, rolcanlogin, rolreplication, rolbypassrls "
                 + "FROM pg_roles WHERE rolname = ?")) {
      statement.setString(1, TenantRoleName.forTenant(a.id()).value());
      try (ResultSet row = statement.executeQuery()) {
        assertTrue(row.next());
        assertEquals(30, row.getInt("rolconnlimit"));
        assertFalse(row.getBoolean("rolsuper"));
        assertFalse(row.getBoolean("rolcreatedb"));
        assertFalse(row.getBoolean("rolcreaterole"));
        assertTrue(row.getBoolean("rolcanlogin"));
        assertFalse(row.getBoolean("rolreplication"));
        assertFalse(row.getBoolean("rolbypassrls"));
      }
    }
  }

  @Test
  void aTableAddedByALaterMigrationBecomesUsableAfterTheNextEnsure() throws Exception {
    final Tenant a = newTenant();
    ensureReady(a);
    try (Connection admin = admin(a.database()); Statement statement = admin.createStatement()) {
      statement.execute("CREATE TABLE it_extra (id INT PRIMARY KEY)");
    }
    try (Connection role = asRole(a, a.database())) {
      assertEquals(INSUFFICIENT_PRIVILEGE, stateOf(role, "SELECT * FROM it_extra"));
    }

    ensureReady(a);

    try (Connection role = asRole(a, a.database())) {
      assertEquals("no error", stateOf(role, "INSERT INTO it_extra VALUES (1)"));
      assertEquals("no error", stateOf(role, "SELECT * FROM it_extra"));
    }
  }

  @Test
  void ensuringTwiceKeepsTheSameWorkingPassword() throws Exception {
    final Tenant a = newTenant();
    ensureReady(a);
    final TenantDbCredentials first = this.vault.find(a.id()).orElseThrow();

    ensureReady(a);
    final TenantDbCredentials second = this.vault.find(a.id()).orElseThrow();

    assertEquals(first.user(), second.user());
    assertEquals(first.password(), second.password());
    try (Connection role = asRole(a, a.database())) {
      assertTrue(role.isValid(5));
    }
  }

  @Test
  void theRoleCannotReadOrRewriteTheMigrationHistory() throws Exception {
    final Tenant a = newTenant();
    ensureReady(a);

    try (Connection role = asRole(a, a.database())) {
      assertEquals(INSUFFICIENT_PRIVILEGE, stateOf(role, "SELECT * FROM flyway_schema_history"));
      assertEquals(INSUFFICIENT_PRIVILEGE, stateOf(role, "DELETE FROM flyway_schema_history"));
      assertEquals(INSUFFICIENT_PRIVILEGE, stateOf(role, "UPDATE flyway_schema_history SET success = FALSE"));
    }
  }

  @Test
  void aBusyDatabaseIsSkippedAndNothingIsStored() throws Exception {
    final Tenant a = newTenant();

    try (Connection holder = admin(a.database()); Statement statement = holder.createStatement()) {
      statement.execute("SELECT pg_advisory_lock(" + FlywayTenantSchemaAdapter.ADVISORY_LOCK_KEY + ")");

      assertInstanceOf(AccessOutcome.LockedByAnotherInstance.class, this.access.ensureAccess(target(a)));
      assertTrue(this.vault.find(a.id()).isEmpty());
    }

    assertInstanceOf(AccessOutcome.Ready.class, this.access.ensureAccess(target(a)));
    assertTrue(this.vault.find(a.id()).isPresent());
  }

  @Test
  void aRoleThatAlreadyExistsWithoutStoredCredentialsGetsAFreshPassword() throws Exception {
    final Tenant a = newTenant();
    final String role = TenantRoleName.forTenant(a.id()).value();
    final String oldPassword = "an-old-password-from-a-failed-attempt";
    try (Connection admin = admin("postgres"); Statement statement = admin.createStatement()) {
      statement.execute("CREATE ROLE \"" + role + "\" LOGIN PASSWORD '" + oldPassword + "'");
    }

    ensureReady(a);

    final TenantDbCredentials stored = this.vault.find(a.id()).orElseThrow();
    assertNotEquals(oldPassword, stored.password());
    try (Connection role1 = asRole(a, a.database())) {
      assertTrue(role1.isValid(5));
    }
    final SQLException oldFails = assertThrows(SQLException.class, () -> DriverManager.getConnection(
        PostgresTestSupport.urlOf(a.database()), role, oldPassword));
    assertEquals(INVALID_PASSWORD, oldFails.getSQLState());
  }

  @Test
  void thePasswordIsStoredEncryptedAndBoundToItsTenant() throws Exception {
    final Tenant a = newTenant();
    final Tenant b = newTenant();
    ensureReady(a);
    final TenantDbCredentials credentials = this.vault.find(a.id()).orElseThrow();

    final StoredCredentials raw = new JdbcTenantCredentialRepository(this.master).find(a.id()).orElseThrow();

    assertEquals("k1", raw.password().keyId());
    assertFalse(new String(raw.password().bytes(), java.nio.charset.StandardCharsets.ISO_8859_1).contains(credentials.password()));
    assertEquals(credentials.password(), CIPHER.decrypt(raw.password(), a.id()));
    assertThrows(SecretCryptoException.class, () -> CIPHER.decrypt(raw.password(), b.id()));
  }

  @Test
  void twoTenantsGetDifferentRolesAndDifferentPasswords() {
    final Tenant a = newTenant();
    final Tenant b = newTenant();
    ensureReady(a);
    ensureReady(b);

    final TenantDbCredentials first = this.vault.find(a.id()).orElseThrow();
    final TenantDbCredentials second = this.vault.find(b.id()).orElseThrow();

    assertNotEquals(first.user(), second.user());
    assertNotEquals(first.password(), second.password());
  }

  @Test
  void theApplicationsStockStatementsWorkForTheDmlOnlyRole() {
    final Tenant a = newTenant();
    ensureReady(a);
    final TenantDbCredentials credentials = this.vault.find(a.id()).orElseThrow();
    final String productId = TenantFixtures.insertProduct(adminSource(a.database()), a.id());
    final DataSource asRole = new DriverManagerDataSource(
        PostgresTestSupport.urlOf(a.database()), credentials.user(), credentials.password());
    final Clock clock = Clock.systemUTC();
    final JdbcStockLevelRepository levels = new JdbcStockLevelRepository(asRole, clock);
    final JdbcStockMovementAppender appender = new JdbcStockMovementAppender(asRole, new UuidV7Generator(clock), clock, a::id);

    final var appended = appender.appendIfAbsent(StockMovement.builder().typeMvt(StockMovementType.IN).quantity(5)
        .dateMvt(LocalDate.now()).productId(productId).idempotencyKey("k1").createdBy("it").deleted(false).build());
    levels.increase(productId, 5);

    assertTrue(appended.isPresent());
    assertTrue(appender.appendIfAbsent(StockMovement.builder().typeMvt(StockMovementType.IN).quantity(5)
        .dateMvt(LocalDate.now()).productId(productId).idempotencyKey("k1").createdBy("it").deleted(false).build()).isEmpty());
    assertTrue(levels.decreaseIfAvailable(productId, 3));
    assertFalse(levels.decreaseIfAvailable(productId, 3));
    assertEquals(2, levels.availableQuantity(productId));
  }

  private Tenant newTenant() {
    final String database = PostgresTestSupport.createDatabase("tenant");
    Flyway.configure()
        .dataSource(PostgresTestSupport.urlOf(database), ADMIN.adminUsername(), ADMIN.adminPassword())
        .locations("classpath:db/migration/tenant")
        .load()
        .migrate();
    return new Tenant(TenantFixtures.insertTenant(this.master, this.shardId, database, "ACTIVE", false), database);
  }

  private void ensureReady(final Tenant tenant) {
    assertInstanceOf(AccessOutcome.Ready.class, this.access.ensureAccess(target(tenant)));
  }

  private static TenantAccessTarget target(final Tenant tenant) {
    return new TenantAccessTarget(tenant.id(),
        new TenantMigrationTarget(PostgresTestSupport.host(), PostgresTestSupport.port(), tenant.database()));
  }

  private Connection asRole(final Tenant tenant, final String database) throws SQLException {
    final TenantDbCredentials credentials = this.vault.find(tenant.id()).orElseThrow();
    final Connection connection =
        DriverManager.getConnection(PostgresTestSupport.urlOf(database), credentials.user(), credentials.password());
    connection.setAutoCommit(true);
    return connection;
  }

  private static Connection admin(final String database) throws SQLException {
    return DriverManager.getConnection(PostgresTestSupport.urlOf(database), ADMIN.adminUsername(), ADMIN.adminPassword());
  }

  private static DataSource adminSource(final String database) {
    return new DriverManagerDataSource(PostgresTestSupport.urlOf(database), ADMIN.adminUsername(), ADMIN.adminPassword());
  }

  private static String stateOf(final Connection connection, final String sql) {
    try (Statement statement = connection.createStatement()) {
      statement.execute(sql);
      return "no error";
    } catch (final SQLException e) {
      return e.getSQLState();
    }
  }

  private static int setting(final Connection connection, final String name) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement("SELECT setting::int FROM pg_settings WHERE name = ?")) {
      statement.setString(1, name);
      try (ResultSet row = statement.executeQuery()) {
        row.next();
        return row.getInt(1);
      }
    }
  }

  private static String randomKey() {
    final byte[] key = new byte[32];
    new SecureRandom().nextBytes(key);
    return Base64.getEncoder().encodeToString(key);
  }

  private record Tenant(String id, String database) {
  }
}
