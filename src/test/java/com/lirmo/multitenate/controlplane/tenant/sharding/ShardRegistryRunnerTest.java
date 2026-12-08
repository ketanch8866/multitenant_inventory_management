package com.lirmo.multitenate.controlplane.tenant.infrastructure.sharding;

import com.lirmo.multitenate.controlplane.tenant.domain.model.ShardEndpointChange;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.ShardEndpointPort;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShardRegistryRunnerTest {

  private static final ShardRegistryProperties.Endpoint FIRST =
      new ShardRegistryProperties.Endpoint("shard-01", "localhost", 5433);
  private static final ShardRegistryProperties.Endpoint SECOND =
      new ShardRegistryProperties.Endpoint("shard-02", "localhost", 5434);

  @Test
  void doesNothingWhileTheRegistryIsSwitchedOff() {
    final RecordingEndpoints endpoints = new RecordingEndpoints();

    runner(false, endpoints, FIRST, SECOND).run(null);

    assertTrue(endpoints.calls().isEmpty());
  }

  @Test
  void pointsEveryConfiguredShardAtItsAddress() {
    final RecordingEndpoints endpoints = new RecordingEndpoints();

    runner(true, endpoints, FIRST, SECOND).run(null);

    assertEquals(List.of("shard-01=localhost:5433", "shard-02=localhost:5434"), endpoints.calls());
  }

  @Test
  void aShardThatIsNotRegisteredDoesNotKeepTheNextOneFromBeingApplied() {
    final RecordingEndpoints endpoints = new RecordingEndpoints();
    endpoints.answer("shard-01", ShardEndpointChange.UNKNOWN_SHARD);

    runner(true, endpoints, FIRST, SECOND).run(null);

    assertEquals(List.of("shard-01=localhost:5433", "shard-02=localhost:5434"), endpoints.calls());
  }

  @Test
  void aShardThatAlreadyHasItsAddressIsNotAnError() {
    final RecordingEndpoints endpoints = new RecordingEndpoints();
    endpoints.answer("shard-01", ShardEndpointChange.UNCHANGED);

    runner(true, endpoints, FIRST).run(null);

    assertEquals(List.of("shard-01=localhost:5433"), endpoints.calls());
  }

  @Test
  void settingsWithoutAnyShardApplyNothing() {
    final RecordingEndpoints endpoints = new RecordingEndpoints();

    new ShardRegistryRunner(new ShardRegistryProperties(true, null), endpoints).run(null);

    assertTrue(endpoints.calls().isEmpty());
  }

  private static ShardRegistryRunner runner(
      final boolean enabled, final ShardEndpointPort endpoints, final ShardRegistryProperties.Endpoint... shards) {
    return new ShardRegistryRunner(new ShardRegistryProperties(enabled, List.of(shards)), endpoints);
  }

  private static final class RecordingEndpoints implements ShardEndpointPort {
    private final List<String> calls = new ArrayList<>();
    private final Map<String, ShardEndpointChange> answers = new HashMap<>();

    void answer(final String shardKey, final ShardEndpointChange change) {
      this.answers.put(shardKey, change);
    }

    List<String> calls() {
      return this.calls;
    }

    @Override
    public ShardEndpointChange repoint(final String shardKey, final String host, final int port) {
      this.calls.add("%s=%s:%d".formatted(shardKey, host, port));
      return this.answers.getOrDefault(shardKey, ShardEndpointChange.CHANGED);
    }
  }
}
