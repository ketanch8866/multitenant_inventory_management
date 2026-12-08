package com.lirmo.multitenate.controlplane.tenant.infrastructure.provisioning;

import com.lirmo.multitenate.controlplane.tenant.application.usecases.TenantProvisioner;
import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantCredentialVault;
import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;
import com.lirmo.multitenate.controlplane.tenant.domain.model.ProvisioningPolicy;
import com.lirmo.multitenate.controlplane.tenant.domain.model.ProvisioningStep;
import com.lirmo.multitenate.controlplane.tenant.domain.model.RemovalOutcome;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantAccessTarget;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantMigrationTarget;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.access.PostgresTenantDatabaseRemover;
import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaMigrationPolicy;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.model.ShardStatus;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantRoleName;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantSlug;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantStatus;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.ShardRepository;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantAdminBootstrapPort;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantProvisioningPort;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
import com.lirmo.multitenate.controlplane.tenant.application.usecases.TenantSchemaMigrator;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.access.JdbcTenantCredentialRepository;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.access.PostgresTenantAccessAdapter;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.access.SecureRandomDbPasswordGenerator;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.access.TenantAccessProperties;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.adapter.DriverManagerAdminConnectionFactory;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.adapter.JdbcTenantProvisioningAdapter;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantDatasourceProperties;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.schema.ClasspathRequiredSchemaVersionProvider;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.schema.FlywayTenantSchemaAdapter;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.schema.JdbcTenantSchemaStateRepository;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.schema.MicrometerSchemaMigrationMetrics;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.schema.TenantSchemaProperties;
import com.lirmo.multitenate.shared.crypto.AesGcmSecretCipher;
import com.lirmo.multitenate.shared.crypto.CryptoProperties;
import com.lirmo.multitenate.shared.id.UuidV7Generator;
import com.lirmo.multitenate.shared.models.PageResult;
import com.lirmo.multitenate.testsupport.PostgresTestSupport;
import com.lirmo.multitenate.testsupport.TenantFixtures;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;
import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Provisioning from the first step to ACTIVE on a real PostgreSQL: the database is really created, the schema really
 * migrated, the role really made. A failure is forced at each step in turn, and one is real (a shard that cannot be
 * reached): each must end FAILED at the right step, and a retry must carry on from there instead of starting over.
 */
class TenantProvisioningEndToEndIT {

  private static final TenantDatasourceProperties ADMIN = new TenantDatasourceProperties(
      PostgresTestSupport.adminUsername(), PostgresTestSupport.adminPassword(), "org.postgresql.Driver", 5);
  private static final TenantAccessProperties ACCESS = new TenantAccessProperties(
      30, Duration.ofSeconds(30), Duration.ofSeconds(5), Duration.ofSeconds(60), 10);
  private static final TenantSchemaProperties SCHEMA = new TenantSchemaProperties(
      List.of("classpath:db/migration/tenant"), false, 4, Duration.ofSeconds(30), Duration.ofHours(1), Duration.ofSeconds(30), 10);
  private static final SchemaMigrationPolicy MIGRATION_POLICY =
      new SchemaMigrationPolicy(4, Duration.ofSeconds(30), Duration.ofHours(1), Duration.ofSeconds(30));

  private final DataSource master = PostgresTestSupport.newDatabase("master");
  private final DataSource maintenance =
      new DriverManagerDataSource(PostgresTestSupport.urlOf("postgres"), ADMIN.adminUsername(), ADMIN.adminPassword());
  private final String shardId;
  private final Steps steps;
  private final TenantProvisioner provisioner;

  TenantProvisioningEndToEndIT() {
    Flyway.configure().dataSource(this.master).locations("classpath:db/migration/master").load().migrate();
    this.shardId = TenantFixtures.insertShard(this.master, PostgresTestSupport.host(), PostgresTestSupport.port());
    final TenantCredentialVault vault = new TenantCredentialVault(new JdbcTenantCredentialRepository(this.master),
        new AesGcmSecretCipher(new CryptoProperties("k1", randomKey(), null, null)), Clock.systemUTC());
    final TenantSchemaMigrator migrator = new TenantSchemaMigrator(
        new JdbcTenantSchemaStateRepository(this.master),
        new FlywayTenantSchemaAdapter(ADMIN, SCHEMA),
        new PostgresTenantAccessAdapter(ADMIN, ACCESS, vault, new SecureRandomDbPasswordGenerator()),
        new ClasspathRequiredSchemaVersionProvider(SCHEMA),
        new MicrometerSchemaMigrationMetrics(new SimpleMeterRegistry()),
        MIGRATION_POLICY, Clock.systemUTC());
    this.steps = new Steps(new JdbcTenantProvisioningAdapter(new DriverManagerAdminConnectionFactory(ADMIN), migrator));
    this.provisioner = new TenantProvisioner(
        new JdbcTenantProvisioningQueue(this.master, new UuidV7Generator(Clock.systemUTC())),
        new Tenants(this.master), new Shards(this.master), this.steps, this.steps,
        new ProvisioningPolicy(Duration.ofMinutes(5)), Clock.systemUTC());
  }

  @Test
  void aNewTenantIsProvisionedFromTheFirstStepToActive() {
    final String id = waitingTenant(this.shardId);

    assertTrue(this.provisioner.provisionNext("w1"));

    assertEquals(Optional.of("ACTIVE"), text("status", id));
    assertEquals(Optional.empty(), text("admin_password", id));
    assertTrue(text("activated_at", id).isPresent());
    assertTrue(databaseExists(dbNameOf(id)));
    assertTrue(roleExists(id));
    assertEquals(Optional.of("MIGRATED"), maintenanceText("SELECT status FROM tenant_schema_state WHERE tenant_id = '" + id + "'"));
    assertEquals(List.of("CREATE_DATABASE:OK:1", "MIGRATE_SCHEMA:OK:1", "SEED_ADMIN:OK:1"), history(id));
    assertEquals(1, this.steps.calls(ProvisioningStep.SEED_ADMIN));
  }

  @Test
  void aFailureCreatingTheDatabaseIsRecordedAndARetryCompletesTheJob() {
    final String id = waitingTenant(this.shardId);
    this.steps.failOnce(ProvisioningStep.CREATE_DATABASE);

    this.provisioner.provisionNext("w1");

    assertFailed(id, "CREATE_DATABASE");
    assertEquals(false, databaseExists(dbNameOf(id)));

    retry(id);
    this.provisioner.provisionNext("w2");

    assertEquals(Optional.of("ACTIVE"), text("status", id));
    assertTrue(databaseExists(dbNameOf(id)));
  }

  @Test
  void aFailureMigratingTheSchemaKeepsTheDatabaseAndARetryResumesWithoutCreatingItAgain() {
    final String id = waitingTenant(this.shardId);
    this.steps.failOnce(ProvisioningStep.MIGRATE_SCHEMA);

    this.provisioner.provisionNext("w1");

    assertFailed(id, "MIGRATE_SCHEMA");
    assertTrue(databaseExists(dbNameOf(id)));
    assertEquals(false, roleExists(id));

    retry(id);
    this.provisioner.provisionNext("w2");

    assertEquals(Optional.of("ACTIVE"), text("status", id));
    assertTrue(roleExists(id));
    assertEquals(1, this.steps.calls(ProvisioningStep.CREATE_DATABASE), "the retry must resume, not start over");
    assertEquals(2, this.steps.calls(ProvisioningStep.MIGRATE_SCHEMA));
    assertEquals(List.of("CREATE_DATABASE:OK:1", "MIGRATE_SCHEMA:FAILED:1", "MIGRATE_SCHEMA:OK:2", "SEED_ADMIN:OK:2"), history(id));
  }

  @Test
  void aFailureSeedingTheAdminKeepsEverythingBeforeItAndARetryFinishes() {
    final String id = waitingTenant(this.shardId);
    this.steps.failOnce(ProvisioningStep.SEED_ADMIN);

    this.provisioner.provisionNext("w1");

    assertFailed(id, "SEED_ADMIN");
    assertTrue(roleExists(id));
    assertEquals(Optional.of("hash"), text("admin_password", id), "the hash is needed for the retry");

    retry(id);
    this.provisioner.provisionNext("w2");

    assertEquals(Optional.of("ACTIVE"), text("status", id));
    assertEquals(Optional.empty(), text("admin_password", id));
    assertEquals(2, this.steps.calls(ProvisioningStep.SEED_ADMIN));
  }

  @Test
  void aRealFailureIsRecordedToo() {
    final String unreachable = TenantFixtures.insertShard(this.master, "127.0.0.1", 1);
    final String id = waitingTenant(unreachable);

    this.provisioner.provisionNext("w1");

    assertFailed(id, "CREATE_DATABASE");
    assertTrue(text("provisioning_error", id).orElseThrow().startsWith("Failed to create database"),
        text("provisioning_error", id).orElseThrow());
    assertNotEquals(0, history(id).size());
  }

  @Test
  void aTenantThatFailedForGoodLeavesNothingBehindOnceItIsAbandoned() {
    final String id = waitingTenant(this.shardId);
    exec("UPDATE shards SET current_tenant_count = 1 WHERE id = :id", this.shardId);
    this.steps.failOnce(ProvisioningStep.MIGRATE_SCHEMA);
    this.provisioner.provisionNext("w1");
    assertFailed(id, "MIGRATE_SCHEMA");
    assertTrue(databaseExists(dbNameOf(id)));

    final RemovalOutcome outcome = new PostgresTenantDatabaseRemover(new DriverManagerAdminConnectionFactory(ADMIN))
        .removeIfUnused(new TenantAccessTarget(id,
            new TenantMigrationTarget(PostgresTestSupport.host(), PostgresTestSupport.port(), dbNameOf(id))));
    new JdbcTenantAbandonment(this.master).forget(id, this.shardId);

    assertInstanceOf(RemovalOutcome.Removed.class, outcome);
    assertEquals(false, databaseExists(dbNameOf(id)));
    assertEquals(false, roleExists(id));
    final int slots = JdbcClient.create(this.master).sql("SELECT current_tenant_count FROM shards WHERE id = :id")
        .param("id", this.shardId).query(Integer.class).single();
    assertEquals(0, slots);
  }

  private void assertFailed(final String id, final String step) {
    assertEquals(Optional.of("FAILED"), text("status", id));
    assertEquals(Optional.of(step), text("provisioning_step", id));
    assertEquals(Optional.of("1"), text("provisioning_attempts", id));
    assertTrue(text("provisioning_error", id).isPresent());
    assertEquals(Optional.empty(), text("provisioning_lease_owner", id));
  }

  private String waitingTenant(final String shard) {
    final String database = "tenant_" + UUID.randomUUID().toString().replace("-", "");
    final String id = TenantFixtures.insertTenant(this.master, shard, database, "PROVISIONING", false);
    exec("UPDATE tenants SET provisioning_step = 'CREATE_DATABASE', admin_password = 'hash' WHERE id = :id", id);
    return id;
  }

  /** What the operator's retry does to the row: back in the queue, the step that failed still recorded. */
  private void retry(final String id) {
    exec("UPDATE tenants SET status = 'PROVISIONING', provisioning_error = NULL, provisioning_lease_owner = NULL, "
        + "provisioning_lease_until = NULL, version = version + 1 WHERE id = :id AND status = 'FAILED'", id);
  }

  private String dbNameOf(final String id) {
    return text("db_name", id).orElseThrow();
  }

  private boolean databaseExists(final String name) {
    return JdbcClient.create(this.maintenance).sql("SELECT count(*) FROM pg_database WHERE datname = :name")
        .param("name", name).query(Integer.class).single() == 1;
  }

  private boolean roleExists(final String tenantId) {
    return JdbcClient.create(this.maintenance).sql("SELECT count(*) FROM pg_roles WHERE rolname = :name")
        .param("name", TenantRoleName.forTenant(tenantId).value()).query(Integer.class).single() == 1;
  }

  private Optional<String> maintenanceText(final String sql) {
    return JdbcClient.create(this.master).sql(sql).query(String.class).optional();
  }

  private void exec(final String sql, final String id) {
    JdbcClient.create(this.master).sql(sql).param("id", id).update();
  }

  private Optional<String> text(final String column, final String id) {
    return JdbcClient.create(this.master).sql("SELECT " + column + "::text FROM tenants WHERE id = :id")
        .param("id", id).query(String.class).optional();
  }

  private List<String> history(final String id) {
    return JdbcClient.create(this.master)
        .sql("SELECT step || ':' || outcome || ':' || attempt FROM tenant_provisioning_steps "
            + "WHERE tenant_id = :id ORDER BY finished_at, started_at, step")
        .param("id", id).query(String.class).list();
  }

  private static String randomKey() {
    final byte[] key = new byte[32];
    new SecureRandom().nextBytes(key);
    return Base64.getEncoder().encodeToString(key);
  }

  /** The real provisioning port, with a way to make one step fail once and a count of how often each ran. */
  private static final class Steps implements TenantProvisioningPort, TenantAdminBootstrapPort {
    private final TenantProvisioningPort real;
    private final Map<ProvisioningStep, Integer> calls = new EnumMap<>(ProvisioningStep.class);
    private final Set<ProvisioningStep> failOnce = EnumSet.noneOf(ProvisioningStep.class);

    Steps(final TenantProvisioningPort real) {
      this.real = real;
    }

    void failOnce(final ProvisioningStep step) {
      this.failOnce.add(step);
    }

    int calls(final ProvisioningStep step) {
      return this.calls.getOrDefault(step, 0);
    }

    @Override
    public void createDatabase(final DbName dbName, final Shard shard) {
      enter(ProvisioningStep.CREATE_DATABASE);
      this.real.createDatabase(dbName, shard);
    }

    @Override
    public void migrateSchema(final String tenantId, final DbName dbName, final Shard shard) {
      enter(ProvisioningStep.MIGRATE_SCHEMA);
      this.real.migrateSchema(tenantId, dbName, shard);
    }

    @Override
    public void bootstrapAdminUser(
        final String tenantId, final DbName dbName, final String username, final String email,
        final String fullName, final String passwordHash) {
      enter(ProvisioningStep.SEED_ADMIN);
    }

    private void enter(final ProvisioningStep step) {
      this.calls.merge(step, 1, Integer::sum);
      if (this.failOnce.remove(step)) {
        throw new IllegalStateException("injected failure at " + step);
      }
    }
  }

  /** Reads tenants straight from the table, which is all the provisioner asks of the repository. */
  private record Tenants(DataSource master) implements TenantRepository {

    @Override
    public Optional<Tenant> findById(final String id) {
      return JdbcClient.create(this.master).sql("""
          SELECT id, company_name, company_code, email, slug, db_name, status, shard_id, provisioning_step,
                 provisioning_error, provisioning_attempts, last_provisioning_attempt_at, provisioning_lease_owner,
                 provisioning_lease_until, admin_full_name, admin_email, admin_username, admin_password,
                 activated_at, version, created_at, created_by, deleted
            FROM tenants WHERE id = :id
          """).param("id", id).query(Tenants::map).optional();
    }

    private static Tenant map(final ResultSet row, final int rowNumber) throws SQLException {
      final String step = row.getString("provisioning_step");
      return Tenant.builder()
          .id(row.getString("id"))
          .companyName(row.getString("company_name"))
          .companyCode(row.getString("company_code"))
          .email(row.getString("email"))
          .slug(TenantSlug.ofRaw(row.getString("slug")))
          .dbName(DbName.ofRaw(row.getString("db_name")))
          .status(TenantStatus.valueOf(row.getString("status")))
          .shardId(row.getString("shard_id"))
          .provisioningStep(step == null ? null : ProvisioningStep.valueOf(step))
          .provisioningError(row.getString("provisioning_error"))
          .provisioningAttempts(row.getInt("provisioning_attempts"))
          .lastProvisioningAttemptAt(instant(row, "last_provisioning_attempt_at"))
          .provisioningLeaseOwner(row.getString("provisioning_lease_owner"))
          .provisioningLeaseUntil(instant(row, "provisioning_lease_until"))
          .adminFullName(row.getString("admin_full_name"))
          .adminEmail(row.getString("admin_email"))
          .adminUsername(row.getString("admin_username"))
          .adminPasswordHash(row.getString("admin_password"))
          .activatedAt(instant(row, "activated_at"))
          .version(row.getLong("version"))
          .createdAt(instant(row, "created_at"))
          .createdBy(row.getString("created_by"))
          .deleted(row.getBoolean("deleted"))
          .build();
    }

    private static Instant instant(final ResultSet row, final String column) throws SQLException {
      final Timestamp value = row.getTimestamp(column);
      return value == null ? null : value.toInstant();
    }

    @Override
    public Tenant save(final Tenant tenant) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Optional<Tenant> findBySlugAndDeletedFalse(final TenantSlug slug) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Optional<Tenant> findByCompanyCodeAndDeletedFalse(final String companyCode) {
      throw new UnsupportedOperationException();
    }

    @Override
    public PageResult<Tenant> findAll(final int page, final int size) {
      throw new UnsupportedOperationException();
    }

    @Override
    public boolean existsBySlugAndDeletedFalse(final TenantSlug slug) {
      throw new UnsupportedOperationException();
    }

    @Override
    public boolean existsByCompanyCodeAndDeletedFalse(final String companyCode) {
      throw new UnsupportedOperationException();
    }

    @Override
    public boolean existsByEmailAndDeletedFalse(final String email) {
      throw new UnsupportedOperationException();
    }
  }

  private record Shards(DataSource master) implements ShardRepository {

    @Override
    public Optional<Shard> findById(final String id) {
      return JdbcClient.create(this.master)
          .sql("SELECT id, shard_key, host, port, status, max_tenants, current_tenant_count FROM shards WHERE id = :id")
          .param("id", id)
          .query((row, rowNumber) -> Shard.builder()
              .id(row.getString("id"))
              .shardKey(row.getString("shard_key"))
              .host(row.getString("host"))
              .port(row.getInt("port"))
              .status(ShardStatus.valueOf(row.getString("status")))
              .maxTenants(row.getInt("max_tenants"))
              .currentTenantCount(row.getInt("current_tenant_count"))
              .build())
          .optional();
    }

    @Override
    public List<Shard> findAllActiveOrderedByLoad() {
      throw new UnsupportedOperationException();
    }

    @Override
    public Shard save(final Shard shard) {
      throw new UnsupportedOperationException();
    }
  }
}
