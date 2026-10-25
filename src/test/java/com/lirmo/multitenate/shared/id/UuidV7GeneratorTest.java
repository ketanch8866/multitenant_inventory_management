package com.lirmo.multitenate.shared.id;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UuidV7GeneratorTest {

  private static final Instant NOW = Instant.parse("2026-10-24T10:15:30.123Z");

  @Test
  void producesVersion7Rfc9562Uuids() {
    final UUID id = generatorAt(NOW).newId();

    assertEquals(7, id.version());
    assertEquals(2, id.variant());
  }

  @Test
  void embedsTheClockMillisecondsInTheFirst48Bits() {
    final UUID id = generatorAt(NOW).newId();

    assertEquals(NOW.toEpochMilli(), id.getMostSignificantBits() >>> 16);
  }

  @Test
  void laterTimestampsSortAfterEarlierOnes() {
    final UUID earlier = generatorAt(NOW).newId();
    final UUID later = generatorAt(NOW.plusMillis(1)).newId();

    assertTrue(earlier.toString().compareTo(later.toString()) < 0);
  }

  @Test
  void idsAreUnique() {
    final UuidV7Generator generator = generatorAt(NOW);
    final Set<UUID> ids = new HashSet<>();

    for (int i = 0; i < 10_000; i++) {
      ids.add(generator.newId());
    }

    assertEquals(10_000, ids.size());
  }

  private static UuidV7Generator generatorAt(final Instant instant) {
    return new UuidV7Generator(Clock.fixed(instant, ZoneOffset.UTC));
  }
}
