package com.lirmo.multitenate.controlplane.tenant.infrastructure.access;

import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantAccessPolicy;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantRoleName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TenantAccessSqlTest {

  private static final TenantRoleName ROLE = TenantRoleName.forTenant("3f2a9c1e-7b44-4d0e-9a51-0c6e2b8d4f17");
  private static final String PASSWORD = "abcdefghijklmnopqrstuvwxyz0123456789_-ABCDE";
  private static final TenantAccessPolicy POLICY =
      new TenantAccessPolicy(30, Duration.ofSeconds(30), Duration.ofSeconds(5), Duration.ofSeconds(60));

  @Test
  void theRoleIsCreatedWithLoginAndNoPowerBeyondItsOwnDatabase() {
    assertEquals("CREATE ROLE \"t_3f2a9c1e7b444d0e9a510c6e2b8d4f17\" LOGIN PASSWORD '" + PASSWORD + "'"
        + " NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS CONNECTION LIMIT 30",
        TenantAccessSql.createRole(ROLE, PASSWORD, POLICY));
  }

  @Test
  void aPasswordCanBeSetOnAnExistingRole() {
    assertEquals("ALTER ROLE \"t_3f2a9c1e7b444d0e9a510c6e2b8d4f17\" PASSWORD '" + PASSWORD + "'",
        TenantAccessSql.setPassword(ROLE, PASSWORD));
  }

  @Test
  void theRoleSettingsCarryTheLimitsAndTimeouts() {
    final String role = "\"t_3f2a9c1e7b444d0e9a510c6e2b8d4f17\"";

    assertEquals(List.of(
        "ALTER ROLE " + role + " CONNECTION LIMIT 30",
        "ALTER ROLE " + role + " SET statement_timeout = '30s'",
        "ALTER ROLE " + role + " SET lock_timeout = '5s'",
        "ALTER ROLE " + role + " SET idle_in_transaction_session_timeout = '60s'"),
        TenantAccessSql.roleSettings(ROLE, POLICY));
  }

  @Test
  void theDatabaseIsClosedToEveryoneAndOpenedToTheRole() {
    assertEquals(List.of(
        "REVOKE ALL ON DATABASE \"tenant_acme\" FROM PUBLIC",
        "GRANT CONNECT ON DATABASE \"tenant_acme\" TO \"t_3f2a9c1e7b444d0e9a510c6e2b8d4f17\""),
        TenantAccessSql.databaseRules(ROLE, "tenant_acme"));
  }

  @Test
  void theRoleMayChangeRowsButNeverTheStructure() {
    final List<String> rules = TenantAccessSql.schemaRules(ROLE);

    assertEquals("REVOKE ALL ON SCHEMA public FROM PUBLIC", rules.get(0));
    assertTrue(rules.contains("GRANT USAGE ON SCHEMA public TO \"t_3f2a9c1e7b444d0e9a510c6e2b8d4f17\""));
    assertTrue(rules.contains("GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO \"t_3f2a9c1e7b444d0e9a510c6e2b8d4f17\""));
    final String all = String.join(" | ", rules);
    for (final String forbidden : new String[] {"CREATE ON", "ALL PRIVILEGES", "TRUNCATE", "REFERENCES", "TRIGGER", "WITH GRANT OPTION"}) {
      assertFalse(all.contains(forbidden), "must not grant: " + forbidden);
    }
  }

  @Test
  void theMigrationHistoryIsWithheldFromTheRole() {
    assertEquals("REVOKE ALL ON TABLE public.flyway_schema_history FROM \"t_3f2a9c1e7b444d0e9a510c6e2b8d4f17\"",
        TenantAccessSql.withdrawMigrationHistory(ROLE));
  }

  @Test
  void aPasswordThatCouldBreakOutOfItsQuotesIsRefused() {
    for (final String bad : new String[] {null, "", "short", "has'quote-aaaaaaaaaaaaaaaa", "has space aaaaaaaaaaaaaaaa", "semi;colon-aaaaaaaaaaaaaaa",
        "back\\slash-aaaaaaaaaaaaaaaaaa", "x".repeat(129)}) {
      assertThrows(IllegalArgumentException.class, () -> TenantAccessSql.createRole(ROLE, bad, POLICY), "create: " + bad);
      assertThrows(IllegalArgumentException.class, () -> TenantAccessSql.setPassword(ROLE, bad), "set: " + bad);
    }
  }

  @Test
  void aDatabaseNameThatIsNotAPlainIdentifierIsRefused() {
    for (final String bad : new String[] {null, "", "Tenant_A", "tenant-a", "tenant\"; DROP DATABASE x; --", "a b", "a".repeat(64)}) {
      assertThrows(IllegalArgumentException.class, () -> TenantAccessSql.databaseRules(ROLE, bad), "db: " + bad);
    }
  }
}
