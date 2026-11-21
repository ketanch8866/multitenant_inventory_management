package com.lirmo.multitenate.controlplane.tenant.infrastructure.access;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecureRandomDbPasswordGeneratorTest {

  private final SecureRandomDbPasswordGenerator generator = new SecureRandomDbPasswordGenerator();

  @Test
  void aPasswordIsFortyThreeUrlSafeCharacters() {
    for (int i = 0; i < 200; i++) {
      final String password = this.generator.next();

      assertEquals(43, password.length());
      assertTrue(password.matches("^[A-Za-z0-9_-]+$"), password);
    }
  }

  @Test
  void everyPasswordIsDifferent() {
    final Set<String> seen = new HashSet<>();
    for (int i = 0; i < 1_000; i++) {
      seen.add(this.generator.next());
    }

    assertEquals(1_000, seen.size());
  }

  @Test
  void aGeneratedPasswordIsAcceptedByTheSqlBuilder() {
    org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> TenantAccessSql.setPassword(
        com.lirmo.multitenate.controlplane.tenant.domain.model.TenantRoleName.forTenant("3f2a9c1e-7b44-4d0e-9a51-0c6e2b8d4f17"), this.generator.next()));
  }
}
