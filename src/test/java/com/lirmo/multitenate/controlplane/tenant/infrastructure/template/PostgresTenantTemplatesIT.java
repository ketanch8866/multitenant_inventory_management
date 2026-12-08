package com.lirmo.multitenate.controlplane.tenant.infrastructure.template;

import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaVersion;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.model.ShardStatus;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TemplateBuild;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantTemplate;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.adapter.DriverManagerAdminConnectionFactory;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantDatasourceProperties;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.schema.ClasspathRequiredSchemaVersionProvider;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.schema.FlywayTenantSchemaAdapter;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.schema.TenantSchemaProperties;
import com.lirmo.multitenate.testsupport.PostgresTestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Template databases against a real PostgreSQL and the real tenant migrations. */
class PostgresTenantTemplatesIT {

  private static final TenantDatasourceProperties ADMIN = new TenantDatasourceProperties(
      PostgresTestSupport.adminUsername(), PostgresTestSupport.adminPassword(), "org.postgresql.Driver", 5);
  private static final TenantSchemaProperties SCHEMA = new TenantSchemaProperties(
      List.of("classpath:db/migration/tenant"), false, 4, Duration.ofSeconds(30), Duration.ofHours(1),
      Duration.ofSeconds(30), 10);

  private final SchemaVersion required = new ClasspathRequiredSchemaVersionProvider(SCHEMA).required();
  private final String ready = TemplateNames.ready(this.required);
  private final String building = TemplateNames.building(this.required);
  private final Shard shard = Shard.builder().id("it-shard").shardKey("it-shard")
      .host(PostgresTestSupport.host()).port(PostgresTestSupport.port())
      .status(ShardStatus.ACTIVE).maxTenants(10).currentTenantCount(0).build();
  private final PostgresTenantTemplates templates = new PostgresTenantTemplates(
      new DriverManagerAdminConnectionFactory(ADMIN), new FlywayTenantSchemaAdapter(ADMIN, SCHEMA));

  @BeforeEach
  void startFromNoTemplates() {
    TemplateTestDatabases.dropAllTemplates();
  }

  @AfterEach
  void leaveNoTemplates() {
    TemplateTestDatabases.dropAllTemplates();
  }

  @Test
  void buildingLeavesOneFinishedTemplateWithTheWholeSchemaAndNothingElse() {
    assertEquals(TemplateBuild.BUILT, this.templates.ensure(this.shard, this.required));

    assertTrue(TemplateTestDatabases.isTemplate(this.ready));
    assertFalse(TemplateTestDatabases.allowsConnections(this.ready), "nobody may connect, it would stop copies");
    assertFalse(TemplateTestDatabases.exists(this.building));
    assertEquals(Optional.of(new TenantTemplate(this.ready, this.required)),
        this.templates.newestReadyUpTo(this.shard, this.required));

    TemplateTestDatabases.run("CREATE DATABASE it_tpl_probe TEMPLATE \"" + this.ready + "\"");
    try {
      assertEquals(this.required.toString(), TemplateTestDatabases.scalar("it_tpl_probe",
          "SELECT version FROM flyway_schema_history WHERE success AND version IS NOT NULL "
              + "ORDER BY installed_rank DESC LIMIT 1"));
      assertEquals("4", TemplateTestDatabases.scalar("it_tpl_probe",
          "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public' "
              + "AND table_name IN ('categories', 'products', 'stock_movements', 'stock_levels')"));
    } finally {
      TemplateTestDatabases.drop("it_tpl_probe");
    }
  }

  @Test
  void askingAgainBuildsNothingNew() {
    this.templates.ensure(this.shard, this.required);
    final String before = TemplateTestDatabases.scalar("postgres", "SELECT oid FROM pg_database WHERE datname = '" + this.ready + "'");

    assertEquals(TemplateBuild.ALREADY_READY, this.templates.ensure(this.shard, this.required));

    assertEquals(before, TemplateTestDatabases.scalar("postgres", "SELECT oid FROM pg_database WHERE datname = '" + this.ready + "'"));
  }

  @Test
  void ofSeveralInstancesAskingAtOnceExactlyOneBuilds() throws Exception {
    final ExecutorService pool = Executors.newFixedThreadPool(4);
    try {
      final CountDownLatch start = new CountDownLatch(1);
      final List<Future<TemplateBuild>> answers = new ArrayList<>();
      for (int i = 0; i < 4; i++) {
        answers.add(pool.submit(() -> {
          start.await();
          return this.templates.ensure(this.shard, this.required);
        }));
      }
      start.countDown();
      final List<TemplateBuild> outcomes = new ArrayList<>();
      for (final Future<TemplateBuild> answer : answers) {
        outcomes.add(answer.get(120, TimeUnit.SECONDS));
      }

      assertEquals(1, outcomes.stream().filter(outcome -> outcome == TemplateBuild.BUILT).count(), outcomes.toString());
      assertTrue(TemplateTestDatabases.isTemplate(this.ready));
      assertFalse(TemplateTestDatabases.exists(this.building));
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void aBuildThatDiedHalfwayIsReplacedAndNeverTrusted() {
    TemplateTestDatabases.run("CREATE DATABASE \"" + this.building + "\"");
    TemplateTestDatabases.runIn(this.building, "CREATE TABLE leftover (id int)");

    assertEquals(TemplateBuild.BUILT, this.templates.ensure(this.shard, this.required));

    assertFalse(TemplateTestDatabases.exists(this.building));
    TemplateTestDatabases.run("CREATE DATABASE it_tpl_probe TEMPLATE \"" + this.ready + "\"");
    try {
      assertEquals("0", TemplateTestDatabases.scalar("it_tpl_probe",
          "SELECT count(*) FROM information_schema.tables WHERE table_name = 'leftover'"));
    } finally {
      TemplateTestDatabases.drop("it_tpl_probe");
    }
  }

  @Test
  void aNameTakenByAPlainDatabaseStopsTheBuildAndLeavesNoDebris() {
    TemplateTestDatabases.run("CREATE DATABASE \"" + this.ready + "\"");

    assertThrows(IllegalStateException.class, () -> this.templates.ensure(this.shard, this.required));

    assertFalse(TemplateTestDatabases.exists(this.building));
    assertFalse(TemplateTestDatabases.isTemplate(this.ready));
  }

  @Test
  void theNewestTemplateNotNewerThanTheSchemaIsTheOneChosen() {
    TemplateTestDatabases.fakeTemplate("tpl_tenant_v1");
    TemplateTestDatabases.fakeTemplate("tpl_tenant_v9");

    assertEquals(Optional.of("tpl_tenant_v1"), nameOf(SchemaVersion.of("5")));
    assertEquals(Optional.of("tpl_tenant_v9"), nameOf(SchemaVersion.of("9")));
    assertEquals(Optional.of("tpl_tenant_v9"), nameOf(SchemaVersion.of("12")));
    assertEquals(Optional.empty(), nameOf(SchemaVersion.of("0.5")));
  }

  @Test
  void aTemplateStillBeingBuiltIsNotOfferedToAnyone() {
    TemplateTestDatabases.run("CREATE DATABASE \"" + this.building + "\"");

    assertEquals(Optional.empty(), this.templates.newestReadyUpTo(this.shard, this.required));
  }

  @Test
  void retiringDropsTheOnesTheSchemaNoLongerNeedsAndNeverNewerOnes() {
    for (final String version : new String[] {"1", "2", "3", "9"}) {
      TemplateTestDatabases.fakeTemplate("tpl_tenant_v" + version);
    }

    assertEquals(2, this.templates.retire(this.shard, SchemaVersion.of("3"), 1));

    assertFalse(TemplateTestDatabases.exists("tpl_tenant_v1"));
    assertFalse(TemplateTestDatabases.exists("tpl_tenant_v2"));
    assertTrue(TemplateTestDatabases.isTemplate("tpl_tenant_v3"));
    assertTrue(TemplateTestDatabases.isTemplate("tpl_tenant_v9"), "newer code may be copying from it");
  }

  @Test
  void retiringAlwaysKeepsAtLeastOne() {
    TemplateTestDatabases.fakeTemplate("tpl_tenant_v1");
    TemplateTestDatabases.fakeTemplate("tpl_tenant_v2");

    assertEquals(1, this.templates.retire(this.shard, SchemaVersion.of("2"), 0));

    assertFalse(TemplateTestDatabases.exists("tpl_tenant_v1"));
    assertTrue(TemplateTestDatabases.isTemplate("tpl_tenant_v2"));
  }

  @Test
  void retiringNeverTouchesADatabaseThatIsNotATemplateOfOurs() {
    TemplateTestDatabases.run("CREATE DATABASE tpl_tenant_v1"); // only the name of a template, not the flags
    TemplateTestDatabases.fakeTemplate("it_someone_elses_template");
    TemplateTestDatabases.run("CREATE DATABASE tenant_0123456789abcdef0123456789abcdef");
    try {
      assertEquals(0, this.templates.retire(this.shard, SchemaVersion.of("99"), 1));

      assertTrue(TemplateTestDatabases.exists("tpl_tenant_v1"));
      assertTrue(TemplateTestDatabases.isTemplate("it_someone_elses_template"));
      assertTrue(TemplateTestDatabases.exists("tenant_0123456789abcdef0123456789abcdef"));
    } finally {
      TemplateTestDatabases.drop("it_someone_elses_template");
      TemplateTestDatabases.drop("tenant_0123456789abcdef0123456789abcdef");
    }
  }

  private Optional<String> nameOf(final SchemaVersion version) {
    return this.templates.newestReadyUpTo(this.shard, version).map(TenantTemplate::dbName);
  }
}
