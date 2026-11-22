package com.lirmo.multitenate.controlplane.tenant.application.usecases;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantSchemaOutdatedException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.*;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.ShardRepository;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantAccessPort;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantConnectionCache;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
import com.lirmo.multitenate.shared.models.PageResult;
import com.lirmo.multitenate.testsupport.InMemoryTenantCredentialRepository;
import com.lirmo.multitenate.testsupport.MutableClock;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TenantCredentialRotatorTest {

  private final List<String> journal = new ArrayList<>();
  private final Map<String, Tenant> tenantsById = new HashMap<>();
  private final Map<String, Shard> shardsById = new HashMap<>();
  private final MutableClock clock = new MutableClock(Instant.parse("2026-11-18T10:00:00Z"));
  private final InMemoryTenantCredentialRepository credentials = new InMemoryTenantCredentialRepository();
  private final StubAccess access = new StubAccess(this.journal);
  private final TenantCredentialRotator rotator = rotatorWith(new RotationPolicy(Duration.ofDays(90), 5));
  private final SchemaMigrationPolicy schemaPolicy =
      new SchemaMigrationPolicy(1, Duration.ofSeconds(30), Duration.ofHours(1), Duration.ofSeconds(45));

  private static Tenant tenant(
      final String id, final String shardId, final String database, final TenantStatus status, final boolean deleted) {
    return Tenant.builder().id(id).shardId(shardId).dbName(DbName.ofRaw(database)).status(status).deleted(deleted).build();
  }

  @Test
  void rotatesAnActiveTenantOnItsOwnShardAndOnlyThenDropsItsConnections() {
    activeTenant("t1", "s1", "tenant_acme");
    shard("s1", "db1", 5433);

    this.rotator.rotate("t1", "ops");

    assertEquals(List.of("rotate t1 db1:5433/tenant_acme", "evict t1"), this.journal);
  }

  @Test
  void anUnknownTenantIsNotFound() {
    assertThrows(ResourceNotFoundException.class, () -> this.rotator.rotate("nobody", "ops"));

    assertEquals(List.of(), this.journal);
  }

  @Test
  void aDeletedTenantIsNotFound() {
    this.tenantsById.put("t1", tenant("t1", "s1", "tenant_acme", TenantStatus.ACTIVE, true));
    shard("s1", "db1", 5433);

    assertThrows(ResourceNotFoundException.class, () -> this.rotator.rotate("t1", "ops"));

    assertEquals(List.of(), this.journal);
  }

  @Test
  void aTenantThatIsNotActiveIsRefused() {
    this.tenantsById.put("t1", tenant("t1", "s1", "tenant_acme", TenantStatus.SUSPENDED, false));
    shard("s1", "db1", 5433);

    assertThrows(TenantDomainException.class, () -> this.rotator.rotate("t1", "ops"));

    assertEquals(List.of(), this.journal);
  }

  @Test
  void aMissingShardStopsTheRotationBeforeAnythingIsTouched() {
    activeTenant("t1", "s-gone", "tenant_acme");

    assertThrows(TenantDomainException.class, () -> this.rotator.rotate("t1", "ops"));

    assertEquals(List.of(), this.journal);
  }

  @Test
  void aBusyDatabaseTellsTheClientWhenToComeBackAndKeepsTheConnections() {
    activeTenant("t1", "s1", "tenant_acme");
    shard("s1", "db1", 5433);
    this.access.outcome = new AccessOutcome.LockedByAnotherInstance();

    final TenantSchemaOutdatedException busy =
        assertThrows(TenantSchemaOutdatedException.class, () -> this.rotator.rotate("t1", "ops"));

    assertEquals(45, busy.getRetryAfterSeconds());
    assertEquals(List.of("rotate t1 db1:5433/tenant_acme"), this.journal);
  }

  @Test
  void aFailedRotationKeepsTheConnectionsAndTheError() {
    activeTenant("t1", "s1", "tenant_acme");
    shard("s1", "db1", 5433);
    this.access.failure = new IllegalStateException("the shard is down");

    final IllegalStateException failed =
        assertThrows(IllegalStateException.class, () -> this.rotator.rotate("t1", "ops"));

    assertEquals("the shard is down", failed.getMessage());
    assertEquals(List.of("rotate t1 db1:5433/tenant_acme"), this.journal);
  }

  @Test
  void aScheduledRunRotatesThePasswordsOlderThanTheLimitAndAsksForALimitedBatch() {
    activeTenant("t1", "s1", "tenant_acme");
    activeTenant("t2", "s1", "tenant_beta");
    shard("s1", "db1", 5433);
    this.credentials.dueFor(List.of("t1", "t2"));

    final RotationReport report = this.rotator.rotateDue();

    assertEquals(new RotationReport(2, 0), report);
    assertEquals(Instant.parse("2026-08-20T10:00:00Z"), this.credentials.lastCutoff());
    assertEquals(5, this.credentials.lastLimit());
    assertEquals(List.of("rotate t1 db1:5433/tenant_acme", "evict t1", "rotate t2 db1:5433/tenant_beta", "evict t2"),
        this.journal);
  }

  @Test
  void oneTenantFailingDoesNotStopTheOthers() {
    activeTenant("t2", "s1", "tenant_beta");
    shard("s1", "db1", 5433);
    this.credentials.dueFor(List.of("t1-has-no-row", "t2"));

    final RotationReport report = this.rotator.rotateDue();

    assertEquals(new RotationReport(1, 1), report);
    assertEquals(List.of("rotate t2 db1:5433/tenant_beta", "evict t2"), this.journal);
  }

  @Test
  void aBusyTenantCountsAsFailedSoTheNextRunTriesAgain() {
    activeTenant("t1", "s1", "tenant_acme");
    shard("s1", "db1", 5433);
    this.access.outcome = new AccessOutcome.LockedByAnotherInstance();
    this.credentials.dueFor(List.of("t1"));

    assertEquals(new RotationReport(0, 1), this.rotator.rotateDue());
  }

  @Test
  void nothingDueRotatesNothing() {
    assertEquals(new RotationReport(0, 0), this.rotator.rotateDue());
    assertEquals(List.of(), this.journal);
  }

  @Test
  void aMaximumAgeOfZeroAsksForEveryPasswordUpToNow() {
    final TenantCredentialRotator everything = rotatorWith(new RotationPolicy(Duration.ZERO, 5));

    everything.rotateDue();

    assertEquals(Instant.parse("2026-11-18T10:00:00Z"), this.credentials.lastCutoff());
  }

  private TenantCredentialRotator rotatorWith(final RotationPolicy policy) {
    return new TenantCredentialRotator(new Tenants(this.tenantsById), new Shards(this.shardsById), this.access,
        new Cache(this.journal), this.credentials, this.schemaPolicy, policy, this.clock);
  }

  private void activeTenant(final String id, final String shardId, final String database) {
    this.tenantsById.put(id, tenant(id, shardId, database, TenantStatus.ACTIVE, false));
  }

  private void shard(final String id, final String host, final int port) {
    this.shardsById.put(id, Shard.builder().id(id).host(host).port(port).build());
  }

  private static final class StubAccess implements TenantAccessPort {
    private final List<String> journal;
    private AccessOutcome outcome = new AccessOutcome.Ready();
    private RuntimeException failure;

    StubAccess(final List<String> journal) {
      this.journal = journal;
    }

    @Override
    public AccessOutcome ensureAccess(final TenantAccessTarget target) {
      throw new UnsupportedOperationException();
    }

    @Override
    public AccessOutcome rotatePassword(final TenantAccessTarget target) {
      this.journal.add("rotate %s %s:%d/%s".formatted(target.tenantId(), target.database().host(),
          target.database().port(), target.database().dbName()));
      if (this.failure != null) {
        throw this.failure;
      }
      return this.outcome;
    }
  }

  private record Cache(List<String> journal) implements TenantConnectionCache {

    @Override
    public void evict(final String tenantId) {
      this.journal.add("evict " + tenantId);
    }
  }

  private record Tenants(Map<String, Tenant> byId) implements TenantRepository {

    @Override
    public Optional<Tenant> findById(final String id) {
      return Optional.ofNullable(this.byId.get(id));
    }

    @Override
    public Tenant save(final Tenant tenant) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Optional<Tenant> findBySlugAndDeletedFalse(final TenantSlug slug) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Optional<Tenant> findByCompanyCodeAndDeletedFalse(final String companyCode) {
      throw new UnsupportedOperationException();
    }

    @Override
    public PageResult<Tenant> findAll(final int page, final int size) {
      throw new UnsupportedOperationException();
    }

    @Override
    public boolean existsBySlugAndDeletedFalse(final TenantSlug slug) {
      throw new UnsupportedOperationException();
    }

    @Override
    public boolean existsByCompanyCodeAndDeletedFalse(final String companyCode) {
      throw new UnsupportedOperationException();
    }

    @Override
    public boolean existsByEmailAndDeletedFalse(final String email) {
      throw new UnsupportedOperationException();
    }
  }

  private record Shards(Map<String, Shard> byId) implements ShardRepository {

    @Override
    public Optional<Shard> findById(final String id) {
      return Optional.ofNullable(this.byId.get(id));
    }

    @Override
    public List<Shard> findAllActiveOrderedByLoad() {
      throw new UnsupportedOperationException();
    }

    @Override
    public Shard save(final Shard shard) {
      throw new UnsupportedOperationException();
    }
  }
}
