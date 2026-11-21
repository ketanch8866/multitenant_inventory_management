package com.lirmo.multitenate.controlplane.tenant.domain.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SchemaVersionTest {

  @Test
  void parsesDottedNumbers() {
    assertEquals(List.of(1L, 4L), SchemaVersion.of("1.4").parts());
  }

  @Test
  void comparesPartsAsNumbersNotAsText() {
    assertTrue(SchemaVersion.of("10").compareTo(SchemaVersion.of("9")) > 0);
    assertTrue(SchemaVersion.of("1.10").compareTo(SchemaVersion.of("1.9")) > 0);
    assertTrue(SchemaVersion.of("2").compareTo(SchemaVersion.of("10")) < 0);
  }

  @Test
  void trailingZerosDoNotMatter() {
    assertEquals(SchemaVersion.of("1"), SchemaVersion.of("1.0"));
    assertEquals(0, SchemaVersion.of("1.0.0").compareTo(SchemaVersion.of("1")));
    assertEquals("1", SchemaVersion.of("1.0").toString());
    assertEquals(SchemaVersion.of("0"), SchemaVersion.of("0.0"));
  }

  @Test
  void aMissingPartCountsAsZero() {
    assertTrue(SchemaVersion.of("2").compareTo(SchemaVersion.of("2.1")) < 0);
    assertTrue(SchemaVersion.of("2.0.0.1").compareTo(SchemaVersion.of("2")) > 0);
  }

  @Test
  void timestampStyleVersionsFit() {
    assertTrue(SchemaVersion.of("20261107120000").compareTo(SchemaVersion.of("20261107115959")) > 0);
  }

  @Test
  void rejectsAnythingThatIsNotADottedNumber() {
    for (final String bad : new String[] {"", " ", "v1", "1..2", "1.", ".1", "-1", "1.a", "1,2", "1234567890123456789"}) {
      assertThrows(IllegalArgumentException.class, () -> SchemaVersion.of(bad), "should reject: " + bad);
    }
    assertThrows(IllegalArgumentException.class, () -> SchemaVersion.of(null));
  }
}
