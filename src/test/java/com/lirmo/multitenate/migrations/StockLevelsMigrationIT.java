package com.lirmo.multitenate.migrations;

import com.lirmo.multitenate.testsupport.PostgresTestSupport;
import com.lirmo.multitenate.testsupport.TenantFixtures;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tenant V2 on a database that already has a ledger, the situation every existing tenant is in.
 */
class StockLevelsMigrationIT {

  private static final String TENANT = "it-tenant";

  private static int count(final DataSource tenant, final String sql) {
    return JdbcClient.create(tenant).sql(sql).query(Integer.class).single();
  }

  private static void migrate(final String database, final String target) {
    final var config = Flyway.configure()
        .dataSource(PostgresTestSupport.urlOf(database), PostgresTestSupport.adminUsername(), PostgresTestSupport.adminPassword())
        .locations("classpath:db/migration/tenant");
    (target == null ? config : config.target(target)).load().migrate();
  }

  private static DataSource connect(final String database) {
    return new DriverManagerDataSource(
        PostgresTestSupport.urlOf(database), PostgresTestSupport.adminUsername(), PostgresTestSupport.adminPassword());
  }

  private static int level(final DataSource tenant, final String productId) {
    return JdbcClient.create(tenant).sql("SELECT on_hand FROM stock_levels WHERE product_id = :p")
        .param("p", productId).query(Integer.class).single();
  }

  @Test
  void theBackfillStartsEachLevelAtWhatTheLedgerAddsUpTo() {
    final String database = PostgresTestSupport.createDatabase("tenant");
    migrate(database, "1");
    final DataSource tenant = connect(database);
    final String bolts = TenantFixtures.insertProduct(tenant, TENANT);
    final String nuts = TenantFixtures.insertProduct(tenant, TENANT);
    final String washers = TenantFixtures.insertProduct(tenant, TENANT);
    TenantFixtures.insertMovement(tenant, TENANT, bolts, "IN", 10, false);
    TenantFixtures.insertMovement(tenant, TENANT, bolts, "OUT", 3, false);
    TenantFixtures.insertMovement(tenant, TENANT, bolts, "IN", 100, true);
    TenantFixtures.insertMovement(tenant, TENANT, washers, "IN", 5, false);
    TenantFixtures.insertMovement(tenant, TENANT, washers, "OUT", 5, false);

    migrate(database, null);

    assertEquals(7, level(tenant, bolts), "10 in, 3 out, and the deleted row does not count");
    assertEquals(0, level(tenant, nuts), "a product without movements starts at zero");
    assertEquals(0, level(tenant, washers));
    assertEquals(3, count(tenant, "SELECT count(*) FROM stock_levels"));
  }

  @Test
  void aLedgerThatAddsUpToLessThanZeroStopsTheMigrationAndChangesNothing() {
    final String database = PostgresTestSupport.createDatabase("tenant");
    migrate(database, "1");
    final DataSource tenant = connect(database);
    final String bolts = TenantFixtures.insertProduct(tenant, TENANT);
    TenantFixtures.insertMovement(tenant, TENANT, bolts, "IN", 1, false);
    TenantFixtures.insertMovement(tenant, TENANT, bolts, "OUT", 2, false);

    final RuntimeException stopped = assertThrows(RuntimeException.class, () -> migrate(database, null));

    assertTrue(stopped.getMessage().contains("less than zero"), stopped.getMessage());
    assertFalse(count(tenant, "SELECT count(*) FROM information_schema.tables WHERE table_name = 'stock_levels'") > 0,
        "the table must not exist: the migration is one transaction");
    assertEquals(0, count(tenant, "SELECT count(*) FROM flyway_schema_history WHERE version = '2'"));
  }
}
