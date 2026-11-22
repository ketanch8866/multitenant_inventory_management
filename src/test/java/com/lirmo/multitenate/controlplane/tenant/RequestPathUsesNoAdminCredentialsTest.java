package com.lirmo.multitenate.controlplane.tenant;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * No admin credentials on the request path, as a build rule. The database admin account lives in one settings type;
 * this lists every class allowed to know that type. A request is served with the tenant's own role, so none of them
 * may sit on the request path: they open connections of their own for provisioning, migrations and role work.
 * Adding a user of the admin account has to be a deliberate edit of this list.
 */
class RequestPathUsesNoAdminCredentialsTest {

  private static final Set<String> MAY_KNOW_THE_ADMIN_ACCOUNT = Set.of(
      "Application.java",
      "TenantDatasourceProperties.java",
      "DriverManagerAdminConnectionFactory.java",
      "FlywayTenantSchemaAdapter.java",
      "PostgresTenantAccessAdapter.java");

  @Test
  void onlyProvisioningMigrationAndRoleWorkKnowTheAdminAccount() throws IOException {
    final Set<String> found = new TreeSet<>();
    try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
      for (final Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
        if (Files.readString(file, StandardCharsets.UTF_8).contains("TenantDatasourceProperties")) {
          found.add(file.getFileName().toString());
        }
      }
    }

    assertEquals(new TreeSet<>(MAY_KNOW_THE_ADMIN_ACCOUNT), found,
        "classes that know the database admin account must be exactly the allowed ones");
  }
}
