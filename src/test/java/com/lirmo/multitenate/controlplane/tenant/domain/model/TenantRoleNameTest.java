package com.lirmo.multitenate.controlplane.tenant.domain.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TenantRoleNameTest {

  private static final String TENANT = "3f2a9c1e-7b44-4d0e-9a51-0c6e2b8d4f17";

  @Test
  void isTheTenantUuidWithoutHyphensAfterAPrefix() {
    assertEquals("t_3f2a9c1e7b444d0e9a510c6e2b8d4f17", TenantRoleName.forTenant(TENANT).value());
  }

  @Test
  void upperCaseUuidsGiveTheSameName() {
    assertEquals(TenantRoleName.forTenant(TENANT), TenantRoleName.forTenant(TENANT.toUpperCase()));
  }

  @Test
  void differentTenantsGetDifferentRoles() {
    assertNotEquals(TenantRoleName.forTenant(TENANT), TenantRoleName.forTenant("3f2a9c1e-7b44-4d0e-9a51-0c6e2b8d4f18"));
  }

  @Test
  void isQuotedAsAnIdentifier() {
    assertEquals("\"t_3f2a9c1e7b444d0e9a510c6e2b8d4f17\"", TenantRoleName.forTenant(TENANT).quoted());
  }

  @Test
  void onlyAUuidCanBecomeARole() {
    for (final String bad : new String[] {null, "", "t-1", "acme", TENANT + "0", "3f2a9c1e-7b44-4d0e-9a51-0c6e2b8d4f1", "gggggggg-7b44-4d0e-9a51-0c6e2b8d4f17",
        "3f2a9c1e-7b44-4d0e-9a51-0c6e2b8d4f17\"; DROP ROLE x; --"}) {
      assertThrows(IllegalArgumentException.class, () -> TenantRoleName.forTenant(bad), "should reject: " + bad);
    }
  }

  @Test
  void aRoleNameBuiltDirectlyIsHeldToTheSameShape() {
    for (final String bad : new String[] {null, "", "postgres", "t_short", "T_3f2a9c1e7b444d0e9a510c6e2b8d4f17", "t_3f2a9c1e7b444d0e9a510c6e2b8d4f17x",
        "t_3f2a9c1e7b444d0e9a510c6e2b8d4f1\""}) {
      assertThrows(IllegalArgumentException.class, () -> new TenantRoleName(bad), "should reject: " + bad);
    }
  }
}
