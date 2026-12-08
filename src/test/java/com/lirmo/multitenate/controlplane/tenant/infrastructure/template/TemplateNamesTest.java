package com.lirmo.multitenate.controlplane.tenant.infrastructure.template;

import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaVersion;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TemplateNamesTest {

  @Test
  void aSchemaVersionBecomesADatabaseNameThatCannotBeATenantName() {
    assertEquals("tpl_tenant_v2", TemplateNames.ready(SchemaVersion.of("2")));
    assertEquals("tpl_tenant_v1_4", TemplateNames.ready(SchemaVersion.of("1.4")));
    assertEquals("tpl_tenant_v2_build", TemplateNames.building(SchemaVersion.of("2")));
  }

  @Test
  void trailingZerosAreOneVersionAndSoOneTemplate() {
    assertEquals("tpl_tenant_v1", TemplateNames.ready(SchemaVersion.of("1.0")));
  }

  @Test
  void aFinishedNameGivesItsVersionBack() {
    assertEquals(Optional.of(SchemaVersion.of("12")), TemplateNames.versionOf("tpl_tenant_v12"));
    assertEquals(Optional.of(SchemaVersion.of("1.4")), TemplateNames.versionOf("tpl_tenant_v1_4"));
  }

  @Test
  void versionsOrderAsNumbersSoTenComesAfterNine() {
    final SchemaVersion nine = TemplateNames.versionOf("tpl_tenant_v9").orElseThrow();
    final SchemaVersion ten = TemplateNames.versionOf("tpl_tenant_v10").orElseThrow();

    assertTrue(ten.compareTo(nine) > 0);
  }

  @Test
  void nothingElseIsTakenForATemplate() {
    final String[] notTemplates = {
        "tpl_tenant_v2_build",                      // still being built
        "tenant_0123456789abcdef0123456789abcdef",  // a tenant's database
        "tpl_tenant_v", "tpl_tenant_vx", "tpl_tenant_v1_", "tpl_tenant_v_1",
        "TPL_TENANT_V2", "postgres", "template1", "",
        "tpl_tenant_v01",                           // not the name this class gives version 1
        "tpl_tenant_v1_0"                           // nor this one: trailing zeros are dropped
    };
    for (final String name : notTemplates) {
      assertEquals(Optional.empty(), TemplateNames.versionOf(name), name);
    }
    assertEquals(Optional.empty(), TemplateNames.versionOf(null));
  }

  @Test
  void aVersionPartTooLongToBeAVersionIsNotOurs() {
    assertEquals(Optional.empty(), TemplateNames.versionOf("tpl_tenant_v" + "9".repeat(30)));
  }
}
