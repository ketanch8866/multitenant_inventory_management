package com.lirmo.multitenate.controlplane.tenant.infrastructure.access;

import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantAccessPolicy;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantRoleName;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Every statement that creates or limits a tenant role, as text. Identifiers come from validated value objects and the
 * password from a generator that only produces URL-safe base64, so nothing here is built from free text. Kept apart from
 * the code that runs the statements so the exact text can be tested without a database.
 */
final class TenantAccessSql {

  static final String ROLE_EXISTS = "SELECT 1 FROM pg_roles WHERE rolname = ?";
  static final String HISTORY_TABLE_EXISTS = "SELECT to_regclass('public.flyway_schema_history') IS NOT NULL";

  private static final Pattern SAFE_PASSWORD = Pattern.compile("^[A-Za-z0-9_-]{20,128}$");
  private static final Pattern SAFE_DATABASE = Pattern.compile("^[a-z0-9_]{1,63}$");

  private TenantAccessSql() {
  }

  static String createRole(final TenantRoleName role, final String password, final TenantAccessPolicy policy) {
    return "CREATE ROLE " + role.quoted() + " LOGIN PASSWORD '" + safe(password) + "'"
        + " NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS CONNECTION LIMIT " + policy.connectionLimit();
  }

  static String setPassword(final TenantRoleName role, final String password) {
    return "ALTER ROLE " + role.quoted() + " PASSWORD '" + safe(password) + "'";
  }

  /** Applied every time, so a changed policy reaches roles that already exist. */
  static List<String> roleSettings(final TenantRoleName role, final TenantAccessPolicy policy) {
    final String name = role.quoted();
    return List.of(
        "ALTER ROLE " + name + " CONNECTION LIMIT " + policy.connectionLimit(),
        "ALTER ROLE " + name + " SET statement_timeout = '" + policy.statementTimeout().toSeconds() + "s'",
        "ALTER ROLE " + name + " SET lock_timeout = '" + policy.lockTimeout().toSeconds() + "s'",
        "ALTER ROLE " + name + " SET idle_in_transaction_session_timeout = '"
            + policy.idleInTransactionTimeout().toSeconds() + "s'");
  }

  /** Nobody gets in by default; only this tenant's role is let in. */
  static List<String> databaseRules(final TenantRoleName role, final String database) {
    final String quotedDatabase = "\"" + safeDatabase(database) + "\"";
    return List.of(
        "REVOKE ALL ON DATABASE " + quotedDatabase + " FROM PUBLIC",
        "GRANT CONNECT ON DATABASE " + quotedDatabase + " TO " + role.quoted());
  }

  /** Use the tables, change their rows, never their structure. Repeated after each migration to cover new tables. */
  static List<String> schemaRules(final TenantRoleName role) {
    final String name = role.quoted();
    return List.of(
        "REVOKE ALL ON SCHEMA public FROM PUBLIC",
        "GRANT USAGE ON SCHEMA public TO " + name,
        "GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO " + name,
        "GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO " + name);
  }

  /** The tenant role has no business reading or rewriting which migrations ran. */
  static String withdrawMigrationHistory(final TenantRoleName role) {
    return "REVOKE ALL ON TABLE public.flyway_schema_history FROM " + role.quoted();
  }

  private static String safe(final String password) {
    if (password == null || !SAFE_PASSWORD.matcher(password).matches()) {
      throw new IllegalArgumentException("The password is not made of URL-safe characters only");
    }
    return password;
  }

  private static String safeDatabase(final String database) {
    if (database == null || !SAFE_DATABASE.matcher(database).matches()) {
      throw new IllegalArgumentException("Not a usable tenant database name");
    }
    return database;
  }
}
