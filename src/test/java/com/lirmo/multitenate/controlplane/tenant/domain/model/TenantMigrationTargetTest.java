package com.lirmo.multitenate.controlplane.tenant.domain.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TenantMigrationTargetTest {

  @Test
  void acceptsTheNamesTheShardsAndTenantsActuallyUse() {
    assertDoesNotThrow(() -> new TenantMigrationTarget("postgres-shard01", 5432, "tenant_acme_1"));
    assertDoesNotThrow(() -> new TenantMigrationTarget("localhost", 5433, "tenant_x"));
    assertDoesNotThrow(() -> new TenantMigrationTarget("10.0.12.5", 5432, "tenant_x"));
    assertDoesNotThrow(() -> new TenantMigrationTarget("db_shard_1.internal", 5432, "tenant_x"));
  }

  @Test
  void keepsTheValuesItWasGiven() {
    final TenantMigrationTarget target = new TenantMigrationTarget("shard.test", 6543, "tenant_a");
    assertEquals("shard.test", target.host());
    assertEquals(6543, target.port());
    assertEquals("tenant_a", target.dbName());
  }

  @Test
  void refusesHostsThatCouldChangeTheMeaningOfAJdbcUrl() {
    for (final String host : new String[] {null, "", "a/b", "a?x=1", "a b", "host:5432", "-host", "host-", "a@b", "a#b"}) {
      assertThrows(IllegalArgumentException.class, () -> new TenantMigrationTarget(host, 5432, "tenant_a"), "host: " + host);
    }
  }

  @Test
  void refusesDatabaseNamesThatAreNotPlainLowercaseIdentifiers() {
    for (final String name : new String[] {null, "", "Tenant_A", "tenant-a", "tenant_a;drop", "a/b", "a?b", "tenant a",
        "a".repeat(64)}) {
      assertThrows(IllegalArgumentException.class, () -> new TenantMigrationTarget("shard.test", 5432, name), "db: " + name);
    }
  }

  @Test
  void refusesPortsOutsideTheValidRange() {
    assertThrows(IllegalArgumentException.class, () -> new TenantMigrationTarget("shard.test", 0, "tenant_a"));
    assertThrows(IllegalArgumentException.class, () -> new TenantMigrationTarget("shard.test", 65_536, "tenant_a"));
  }
}
