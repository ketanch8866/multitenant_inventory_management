package com.lirmo.multitenate.controlplane.tenant.infrastructure.schema;

import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaVersion;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ClasspathRequiredSchemaVersionProviderTest {

  @Test
  void readsTheVersionFromAMigrationFileName() {
    assertEquals(Optional.of(SchemaVersion.of("6")),
        ClasspathRequiredSchemaVersionProvider.versionOf("V6__tenant_schema_state.sql"));
  }

  @Test
  void anUnderscoreInTheVersionMeansADot() {
    assertEquals(Optional.of(SchemaVersion.of("1.1")),
        ClasspathRequiredSchemaVersionProvider.versionOf("V1_1__add_index.sql"));
  }

  @Test
  void ignoresFilesThatAreNotVersionedMigrations() {
    for (final String name : new String[] {"R__views.sql", "readme.txt", "V__nothing.sql", "V1_x.sql", "v1__lowercase.sql",
        "V1__.sql", "V1__a.txt", ""}) {
      assertEquals(Optional.empty(), ClasspathRequiredSchemaVersionProvider.versionOf(name), "file: " + name);
    }
    assertEquals(Optional.empty(), ClasspathRequiredSchemaVersionProvider.versionOf(null));
  }

  @Test
  void theHighestVersionWinsAndVersionsAreComparedAsNumbers() {
    final List<String> files = List.of("V1__a.sql", "V10__b.sql", "V9__c.sql", "notes.txt");

    assertEquals(Optional.of(SchemaVersion.of("10")), ClasspathRequiredSchemaVersionProvider.highestOf(files));
  }

  @Test
  void noMigrationsMeansNoVersion() {
    assertEquals(Optional.empty(), ClasspathRequiredSchemaVersionProvider.highestOf(List.of("notes.txt")));
    assertEquals(Optional.empty(), ClasspathRequiredSchemaVersionProvider.highestOf(List.of()));
  }

  @Test
  void buildsTheScanPatternFromAClasspathLocation() {
    assertEquals("classpath*:db/migration/tenant/V*__*.sql",
        ClasspathRequiredSchemaVersionProvider.patternFor("classpath:db/migration/tenant"));
    assertEquals("classpath*:db/migration/tenant/V*__*.sql",
        ClasspathRequiredSchemaVersionProvider.patternFor("classpath:db/migration/tenant/"));
  }

  @Test
  void onlyClasspathLocationsAreSupported() {
    assertThrows(IllegalArgumentException.class,
        () -> ClasspathRequiredSchemaVersionProvider.patternFor("filesystem:/opt/migrations"));
  }
}
