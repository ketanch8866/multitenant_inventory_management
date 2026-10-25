package com.lirmo.multitenate.migrations;

import com.lirmo.multitenate.testsupport.PostgresTestSupport;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The real migration folders, applied to an empty PostgreSQL 18, exactly as provisioning and startup do. */
class MigrationsIT {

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
    assertTrue(tables.containsAll(List.of("categories", "products", "stock_movements")), "tables were: " + tables);
  }

  private static Flyway flywayFor(final DataSource dataSource, final String location) {
    return Flyway.configure()
        .dataSource(dataSource)
        .locations(location)
        .cleanDisabled(true)
        .load();
  }
}
