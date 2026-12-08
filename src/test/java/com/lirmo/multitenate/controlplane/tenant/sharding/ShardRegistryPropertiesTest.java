package com.lirmo.multitenate.controlplane.tenant.infrastructure.sharding;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShardRegistryPropertiesTest {

  private static final String PREFIX = "app.tenant.shard-registry";

  @Test
  void theShardsOfTheSettingsFileAreBoundInTheOrderTheyAreWritten() {
    final ShardRegistryProperties bound = bind(Map.of(
        PREFIX + ".enabled", "true",
        PREFIX + ".shards[0].key", "shard-01",
        PREFIX + ".shards[0].host", "localhost",
        PREFIX + ".shards[0].port", "5433",
        PREFIX + ".shards[1].key", "shard-02",
        PREFIX + ".shards[1].host", "postgres-shard02",
        PREFIX + ".shards[1].port", "5432"));

    assertTrue(bound.enabled());
    assertEquals(List.of(
        new ShardRegistryProperties.Endpoint("shard-01", "localhost", 5433),
        new ShardRegistryProperties.Endpoint("shard-02", "postgres-shard02", 5432)), bound.shards());
  }

  @Test
  void withNothingConfiguredTheRegistryIsOffAndHasNoShards() {
    final ShardRegistryProperties bound = bind(Map.of());

    assertFalse(bound.enabled());
    assertEquals(List.of(), bound.shards());
  }

  @Test
  void aBlankHostStopsTheStartInsteadOfFailingLaterAsAConnection() {
    final Map<String, String> settings = Map.of(
        PREFIX + ".enabled", "true",
        PREFIX + ".shards[0].key", "shard-01",
        PREFIX + ".shards[0].host", "",
        PREFIX + ".shards[0].port", "5433");

    assertThrows(RuntimeException.class, () -> bind(settings));
  }

  @Test
  void theSettingsAreCopiedSoALaterChangeToTheCallersListDoesNotReachThem() {
    final ShardRegistryProperties.Endpoint first = new ShardRegistryProperties.Endpoint("shard-01", "localhost", 5433);
    final List<ShardRegistryProperties.Endpoint> callers = new ArrayList<>(List.of(first));

    final ShardRegistryProperties properties = new ShardRegistryProperties(true, callers);
    callers.add(new ShardRegistryProperties.Endpoint("shard-02", "localhost", 5434));

    assertEquals(List.of(first), properties.shards());
  }

  @Test
  void aShardWithoutAHostIsRejected() {
    final IllegalArgumentException blank = assertThrows(IllegalArgumentException.class,
        () -> new ShardRegistryProperties.Endpoint("shard-01", "  ", 5433));
    final IllegalArgumentException missing = assertThrows(IllegalArgumentException.class,
        () -> new ShardRegistryProperties.Endpoint("shard-01", null, 5433));

    assertTrue(blank.getMessage().contains("shard-01"));
    assertTrue(missing.getMessage().contains("shard-01"));
  }

  @Test
  void aShardWithoutAKeyIsRejected() {
    assertThrows(IllegalArgumentException.class, () -> new ShardRegistryProperties.Endpoint("", "localhost", 5433));
    assertThrows(IllegalArgumentException.class, () -> new ShardRegistryProperties.Endpoint(null, "localhost", 5433));
  }

  @Test
  void aPortOutsideTheValidRangeIsRejected() {
    assertThrows(IllegalArgumentException.class, () -> new ShardRegistryProperties.Endpoint("shard-01", "localhost", 0));
    assertThrows(IllegalArgumentException.class, () -> new ShardRegistryProperties.Endpoint("shard-01", "localhost", 65_536));
    assertEquals(65_535, new ShardRegistryProperties.Endpoint("shard-01", "localhost", 65_535).port());
  }

  private static ShardRegistryProperties bind(final Map<String, String> settings) {
    return new Binder(new MapConfigurationPropertySource(settings)).bindOrCreate(PREFIX, ShardRegistryProperties.class);
  }
}
