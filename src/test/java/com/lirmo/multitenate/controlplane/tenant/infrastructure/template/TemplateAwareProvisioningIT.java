package com.lirmo.multitenate.controlplane.tenant.infrastructure.template;

import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;
import com.lirmo.multitenate.controlplane.tenant.domain.model.MigrationOutcome;
import com.lirmo.multitenate.controlplane.tenant.domain.model.MigrationReport;
import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaVersion;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.model.ShardStatus;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TemplateBuild;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantMigrationTarget;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.MigrateTenantSchemasUseCase;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.adapter.AdminConnectionFactory;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.adapter.DriverManagerAdminConnectionFactory;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.adapter.JdbcTenantProvisioningAdapter;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantDatasourceProperties;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.schema.ClasspathRequiredSchemaVersionProvider;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.schema.FlywayTenantSchemaAdapter;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.schema.TenantSchemaProperties;
import com.lirmo.multitenate.testsupport.PostgresTestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Creating a tenant database through the template-aware port against a real PostgreSQL, with the real Flyway adapter
 * deciding whether a copy counts as migrated.
 */
class TemplateAwareProvisioningIT {

  private static final TenantDatasourceProperties ADMIN = new TenantDatasourceProperties(
      PostgresTestSupport.adminUsername(), PostgresTestSupport.adminPassword(), "org.postgresql.Driver", 5);
  private static final TenantSchemaProperties SCHEMA = schemaAt("classpath:db/migration/tenant");

  private static final String KNOWN_TABLES =
      "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public' "
          + "AND table_name IN ('categories', 'products', 'stock_movements', 'stock_levels')";

  private final AdminConnectionFactory factory = new DriverManagerAdminConnectionFactory(ADMIN);
  private final FlywayTenantSchemaAdapter flyway = new FlywayTenantSchemaAdapter(ADMIN, SCHEMA);
  private final SchemaVersion required = new ClasspathRequiredSchemaVersionProvider(SCHEMA).required();
  private final PostgresTenantTemplates templates = new PostgresTenantTemplates(this.factory, this.flyway);
  private final JdbcTenantProvisioningAdapter plain =
      new JdbcTenantProvisioningAdapter(this.factory, new SchemaStepOnly(this.flyway));
  private final Shard shard = Shard.builder().id("it-shard").shardKey("it-shard")
      .host(PostgresTestSupport.host()).port(PostgresTestSupport.port())
      .status(ShardStatus.ACTIVE).maxTenants(10).currentTenantCount(0).build();
  private final DbName tenantDb = DbName.ofRaw("tenant_" + UUID.randomUUID().toString().replace("-", ""));

  @BeforeEach
  void startFromNoTemplates() {
    TemplateTestDatabases.dropAllTemplates();
  }

  @AfterEach
  void cleanUp() {
    TemplateTestDatabases.dropAllTemplates();
    TemplateTestDatabases.drop(this.tenantDb.getValue());
  }

  @Test
  void withTemplatesOffTheDatabaseIsCreatedEmptyAsAlways() {
    this.templates.ensure(this.shard, this.required);

    provisioning(false).createDatabase(this.tenantDb, this.shard);

    assertTrue(TemplateTestDatabases.exists(this.tenantDb.getValue()));
    assertEquals("0", tablesIn(this.tenantDb.getValue(), KNOWN_TABLES));
  }

  @Test
  void withAReadyTemplateTheDatabaseIsACopyWithTheSchemaAlreadyThere() {
    this.templates.ensure(this.shard, this.required);

    provisioning(true).createDatabase(this.tenantDb, this.shard);

    assertEquals("4", tablesIn(this.tenantDb.getValue(), KNOWN_TABLES));
    assertEquals(this.required.toString(), lastVersion());
  }

  @Test
  void theSchemaStepAcceptsACopyAsAlreadyMigratedAndRunsNothingAgain() {
    this.templates.ensure(this.shard, this.required);
    provisioning(true).createDatabase(this.tenantDb, this.shard);
    final String before = historyFingerprint();

    final MigrationOutcome outcome = this.flyway.migrate(target());

    assertEquals(new MigrationOutcome.Migrated(this.required), outcome);
    assertEquals(before, historyFingerprint(), "no migration may run again on a copy");
  }

  @Test
  void withoutAReadyTemplateItFallsBackToTheEmptyDatabaseOfTheOldWay() {
    provisioning(true).createDatabase(this.tenantDb, this.shard);

    assertTrue(TemplateTestDatabases.exists(this.tenantDb.getValue()));
    assertEquals("0", tablesIn(this.tenantDb.getValue(), KNOWN_TABLES));
  }

  @Test
  void aTemplateThatCannotBeCopiedMakesItFallBackInsteadOfFailingTheTenant() throws Exception {
    this.templates.ensure(this.shard, this.required);
    final String template = TemplateNames.ready(this.required);
    TemplateTestDatabases.run("ALTER DATABASE \"" + template + "\" WITH ALLOW_CONNECTIONS true");

    // PostgreSQL will not copy a database somebody is connected to
    try (Connection sittingInTheTemplate = TemplateTestDatabases.connect(template)) {
      assertNotNull(sittingInTheTemplate);

      provisioning(true).createDatabase(this.tenantDb, this.shard);
    }

    assertTrue(TemplateTestDatabases.exists(this.tenantDb.getValue()));
    assertEquals("0", tablesIn(this.tenantDb.getValue(), KNOWN_TABLES));
  }

  @Test
  void aDatabaseThatAlreadyExistsIsLeftAloneSoARetryDoesNoHarm() {
    this.templates.ensure(this.shard, this.required);
    TemplateTestDatabases.run("CREATE DATABASE \"" + this.tenantDb.getValue() + "\"");
    TemplateTestDatabases.runIn(this.tenantDb.getValue(), "CREATE TABLE marker (id int)");

    provisioning(true).createDatabase(this.tenantDb, this.shard);

    assertEquals("1", tablesIn(this.tenantDb.getValue(),
        "SELECT count(*) FROM information_schema.tables WHERE table_name = 'marker'"));
    assertEquals("0", tablesIn(this.tenantDb.getValue(), KNOWN_TABLES));
  }

  @Test
  void anOlderTemplateIsAStartingPointAndTheSchemaStepBringsItUpToDate(@TempDir final Path onlyTheFirstMigration)
      throws IOException {
    try (InputStream first = getClass().getResourceAsStream("/db/migration/tenant/V1__create_tenant_schema.sql")) {
      assertNotNull(first, "the first tenant migration must be on the classpath");
      Files.copy(first, onlyTheFirstMigration.resolve("V1__create_tenant_schema.sql"), StandardCopyOption.REPLACE_EXISTING);
    }
    final PostgresTenantTemplates ofTheFirstSchema = new PostgresTenantTemplates(this.factory,
        new FlywayTenantSchemaAdapter(ADMIN, schemaAt("filesystem:" + onlyTheFirstMigration.toAbsolutePath())));
    assertEquals(TemplateBuild.BUILT, ofTheFirstSchema.ensure(this.shard, SchemaVersion.of("1")));

    provisioning(true).createDatabase(this.tenantDb, this.shard);

    assertEquals("0", tablesIn(this.tenantDb.getValue(),
        "SELECT count(*) FROM information_schema.tables WHERE table_name = 'stock_levels'"),
        "a copy of the first template has the first schema only");
    assertEquals(new MigrationOutcome.Migrated(this.required), this.flyway.migrate(target()));
    assertEquals("1", tablesIn(this.tenantDb.getValue(),
        "SELECT count(*) FROM information_schema.tables WHERE table_name = 'stock_levels'"));
    assertEquals(this.required.toString(), lastVersion());
  }

  private TemplateAwareProvisioning provisioning(final boolean enabled) {
    return new TemplateAwareProvisioning(this.plain, this.templates, () -> this.required, this.factory,
        new TenantTemplateProperties(enabled, 2, "", Duration.ZERO, Duration.ofMinutes(10)));
  }

  private TenantMigrationTarget target() {
    return new TenantMigrationTarget(this.shard.getHost(), this.shard.getPort(), this.tenantDb.getValue());
  }

  private static String tablesIn(final String database, final String sql) {
    return TemplateTestDatabases.scalar(database, sql);
  }

  private String lastVersion() {
    return TemplateTestDatabases.scalar(this.tenantDb.getValue(),
        "SELECT version FROM flyway_schema_history WHERE success AND version IS NOT NULL ORDER BY installed_rank DESC LIMIT 1");
  }

  private String historyFingerprint() {
    return TemplateTestDatabases.scalar(this.tenantDb.getValue(),
        "SELECT count(*) || '/' || max(installed_rank) || '/' || max(installed_on) FROM flyway_schema_history");
  }

  private static TenantSchemaProperties schemaAt(final String location) {
    return new TenantSchemaProperties(List.of(location), false, 4, Duration.ofSeconds(30), Duration.ofHours(1),
        Duration.ofSeconds(30), 10);
  }

  /** The plain adapter's schema step, which here only needs to migrate one database. */
  private record SchemaStepOnly(FlywayTenantSchemaAdapter schema) implements MigrateTenantSchemasUseCase {
    @Override
    public MigrationReport migratePending() {
      throw new UnsupportedOperationException();
    }

    @Override
    public boolean startInBackground() {
      throw new UnsupportedOperationException();
    }

    @Override
    public MigrationOutcome migrateOne(final String tenantId, final TenantMigrationTarget target) {
      return this.schema.migrate(target);
    }
  }
}
