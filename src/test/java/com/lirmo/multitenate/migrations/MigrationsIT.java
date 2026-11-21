package com.lirmo.multitenate.migrations;

import com.lirmo.multitenate.testsupport.PostgresTestSupport;
import com.lirmo.multitenate.testsupport.TenantFixtures;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The real migration folders, applied to an empty PostgreSQL 18, exactly as provisioning and startup do.
 */
class MigrationsIT {

  private static void insertSchemaState(final JdbcClient jdbc, final String tenantId, final String status) {
    jdbc.sql("""
            INSERT INTO tenant_schema_state (tenant_id, schema_version, status, attempts, updated_at)
            VALUES (:tenantId, '1', :status, 0, now())
            """)
        .param("tenantId", tenantId)
        .param("status", status)
        .update();
  }

  private static Flyway flywayFor(final DataSource dataSource, final String location) {
    return Flyway.configure()
        .dataSource(dataSource)
        .locations(location)
        .cleanDisabled(true)
        .load();
  }

  @Test
  void masterMigrationsApplyToAnEmptyDatabaseAndSeedTheTwoShards() {
    final DataSource master = PostgresTestSupport.newDatabase("master");
    final Flyway flyway = flywayFor(master, "classpath:db/migration/master");

    flyway.migrate();

    flyway.validate();
    assertEquals(0, flyway.info().pending().length);
    final int shardCount = JdbcClient.create(master)
        .sql("SELECT count(*) FROM shards")
        .query(Integer.class)
        .single();
    assertEquals(2, shardCount);
  }

  @Test
  void tenantMigrationsApplyToAnEmptyDatabase() {
    final DataSource tenant = PostgresTestSupport.newDatabase("tenant");
    final Flyway flyway = flywayFor(tenant, "classpath:db/migration/tenant");

    flyway.migrate();

    flyway.validate();
    assertEquals(0, flyway.info().pending().length);
    final List<String> tables = JdbcClient.create(tenant)
        .sql("""
            SELECT table_name
              FROM information_schema.tables
             WHERE table_schema = 'public'
             ORDER BY table_name
            """)
        .query(String.class)
        .list();
    assertTrue(tables.containsAll(List.of("categories", "products", "stock_movements", "stock_levels")), "tables were: " + tables);
  }

  @Test
  void tenantSchemaStateOnlyAcceptsKnownStatusesAndRealTenants() {
    final DataSource master = PostgresTestSupport.newDatabase("master");
    flywayFor(master, "classpath:db/migration/master").migrate();
    final String shardId = TenantFixtures.insertShard(master, "shard.test", 5432);
    final String tenantId = TenantFixtures.insertTenant(master, shardId, "tenant_x", "ACTIVE", false);
    final JdbcClient jdbc = JdbcClient.create(master);

    assertThrows(DataIntegrityViolationException.class, () -> insertSchemaState(jdbc, tenantId, "BOGUS"));
    assertThrows(DataIntegrityViolationException.class, () -> insertSchemaState(jdbc, "no-such-tenant", "MIGRATED"));
    assertDoesNotThrow(() -> insertSchemaState(jdbc, tenantId, "MIGRATED"));
    assertThrows(DataIntegrityViolationException.class, () -> insertSchemaState(jdbc, tenantId, "FAILED"));
  }

  @Test
  void tenantSchemaStateDisappearsWithItsTenant() {
    final DataSource master = PostgresTestSupport.newDatabase("master");
    flywayFor(master, "classpath:db/migration/master").migrate();
    final String shardId = TenantFixtures.insertShard(master, "shard.test", 5432);
    final String tenantId = TenantFixtures.insertTenant(master, shardId, "tenant_y", "ACTIVE", false);
    final JdbcClient jdbc = JdbcClient.create(master);
    insertSchemaState(jdbc, tenantId, "MIGRATED");

    jdbc.sql("DELETE FROM tenants WHERE id = :id").param("id", tenantId).update();

    final int left = jdbc.sql("SELECT count(*) FROM tenant_schema_state").query(Integer.class).single();
    assertEquals(0, left);
  }
}
