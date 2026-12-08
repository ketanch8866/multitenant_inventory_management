package com.lirmo.multitenate.controlplane.tenant.infrastructure.template;

import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaVersion;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.model.ShardStatus;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TemplateBuild;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantTemplate;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.ShardRepository;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantTemplatePort;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TenantTemplateRunnerTest {

  private static final SchemaVersion TWO = SchemaVersion.of("2");

  @Test
  void doesNothingWhileTemplatesAreOff() {
    final RecordingTemplates templates = new RecordingTemplates();

    runner(false, 2, templates, shard("shard-01")).maintainTemplates();

    assertEquals(List.of(), templates.calls());
  }

  @Test
  void suppliesAndTidiesEveryActiveShardInTurn() {
    final RecordingTemplates templates = new RecordingTemplates();

    runner(true, 2, templates, shard("shard-01"), shard("shard-02")).maintainTemplates();

    assertEquals(List.of(
        "ensure shard-01 schema 2", "retire shard-01 schema 2 keep 2",
        "ensure shard-02 schema 2", "retire shard-02 schema 2 keep 2"), templates.calls());
  }

  @Test
  void anUnreachableShardDoesNotKeepTheNextOneFromBeingServed() {
    final RecordingTemplates templates = new RecordingTemplates();
    templates.failOn("shard-01");

    runner(true, 2, templates, shard("shard-01"), shard("shard-02")).maintainTemplates();

    assertEquals(List.of(
        "ensure shard-01 schema 2",
        "ensure shard-02 schema 2", "retire shard-02 schema 2 keep 2"), templates.calls());
  }

  @Test
  void aShardWhereAnotherInstanceIsBuildingIsNotAnError() {
    final RecordingTemplates templates = new RecordingTemplates();
    templates.answer("shard-01", TemplateBuild.BUSY);

    runner(true, 2, templates, shard("shard-01")).maintainTemplates();

    assertEquals(List.of("ensure shard-01 schema 2", "retire shard-01 schema 2 keep 2"), templates.calls());
  }

  @Test
  void passesOnHowManyVersionsToKeep() {
    final RecordingTemplates templates = new RecordingTemplates();

    runner(true, 5, templates, shard("shard-01")).maintainTemplates();

    assertEquals(List.of("ensure shard-01 schema 2", "retire shard-01 schema 2 keep 5"), templates.calls());
  }

  @Test
  void aRunWithoutAnyActiveShardDoesNothing() {
    final RecordingTemplates templates = new RecordingTemplates();

    runner(true, 2, templates).maintainTemplates();

    assertEquals(List.of(), templates.calls());
  }

  private static TenantTemplateRunner runner(
      final boolean enabled, final int keep, final TenantTemplatePort templates, final Shard... shards) {
    final TenantTemplateProperties properties =
        new TenantTemplateProperties(enabled, keep, "", Duration.ZERO, Duration.ofMinutes(10));
    return new TenantTemplateRunner(properties, new FixedShards(List.of(shards)), templates, () -> TWO);
  }

  private static Shard shard(final String key) {
    return Shard.builder().id("id-" + key).shardKey(key).host("localhost").port(5432)
        .status(ShardStatus.ACTIVE).maxTenants(10).currentTenantCount(0).build();
  }

  private record FixedShards(List<Shard> shards) implements ShardRepository {
    @Override
    public Optional<Shard> findById(final String id) {
      throw new UnsupportedOperationException();
    }

    @Override
    public List<Shard> findAllActiveOrderedByLoad() {
      return this.shards;
    }

    @Override
    public Shard save(final Shard shard) {
      throw new UnsupportedOperationException();
    }
  }

  private static final class RecordingTemplates implements TenantTemplatePort {
    private final List<String> calls = new ArrayList<>();
    private final Set<String> failing = new HashSet<>();
    private final Map<String, TemplateBuild> answers = new HashMap<>();

    void failOn(final String shardKey) {
      this.failing.add(shardKey);
    }

    void answer(final String shardKey, final TemplateBuild build) {
      this.answers.put(shardKey, build);
    }

    List<String> calls() {
      return this.calls;
    }

    @Override
    public Optional<TenantTemplate> newestReadyUpTo(final Shard shard, final SchemaVersion version) {
      throw new UnsupportedOperationException();
    }

    @Override
    public TemplateBuild ensure(final Shard shard, final SchemaVersion version) {
      this.calls.add("ensure %s schema %s".formatted(shard.getShardKey(), version));
      if (this.failing.contains(shard.getShardKey())) {
        throw new IllegalStateException("shard unreachable");
      }
      return this.answers.getOrDefault(shard.getShardKey(), TemplateBuild.BUILT);
    }

    @Override
    public int retire(final Shard shard, final SchemaVersion version, final int keep) {
      this.calls.add("retire %s schema %s keep %d".formatted(shard.getShardKey(), version, keep));
      return 0;
    }
  }
}
