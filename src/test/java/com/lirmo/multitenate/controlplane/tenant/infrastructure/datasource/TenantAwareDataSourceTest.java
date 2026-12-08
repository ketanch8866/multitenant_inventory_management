package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantConnectionAdmission;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantSchemaOutdatedException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.model.ShardStatus;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantDbCredentials;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantStatus;
import com.lirmo.multitenate.configuration.tenantConfig.TenantContext;
import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
import com.lirmo.multitenate.testsupport.FakePools;
import com.lirmo.multitenate.testsupport.FakeTenants;
import com.lirmo.multitenate.testsupport.InMemoryShards;
import com.lirmo.multitenate.testsupport.MutableClock;
import com.lirmo.multitenate.testsupport.RecordingPoolMetrics;
import com.lirmo.multitenate.testsupport.TenantObjects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TenantAwareDataSourceTest {

  private final FakeTenants tenants = new FakeTenants(active("t1"), active("t2"),
      active("t3").toBuilder().status(TenantStatus.SUSPENDED).build());
  private final InMemoryShards shards = new InMemoryShards();
  private final FakePools pools = new FakePools();
  private final TenantPoolManager manager = new TenantPoolManager(new TenantPoolProperties("org.postgresql.Driver", 5),
      new TenantPoolCacheProperties(Duration.ofMinutes(10), 150, 0), this.pools, new RecordingPoolMetrics(),
      new MutableClock(Instant.parse("2026-12-01T10:00:00Z")), Runnable::run);
  private final AtomicInteger admissions = new AtomicInteger();
  private volatile RuntimeException refusal;
  private final TenantConnectionAdmission admission = new TenantConnectionAdmission(null, null, null) {
    @Override
    public TenantDbCredentials admit(final String tenantId) {
      TenantAwareDataSourceTest.this.admissions.incrementAndGet();
      if (TenantAwareDataSourceTest.this.refusal != null) {
        throw TenantAwareDataSourceTest.this.refusal;
      }
      return new TenantDbCredentials("t_" + tenantId, "pw-" + tenantId);
    }
  };
  private final TenantAwareDataSource dataSource;

  TenantAwareDataSourceTest() {
    this.shards.add(Shard.builder().id("s1").shardKey("shard-01").host("db1").port(5432)
        .status(ShardStatus.ACTIVE).maxTenants(100).currentTenantCount(3).build());
    this.dataSource = new TenantAwareDataSource(this.manager, this.tenants, this.shards, this.admission);
  }

  @AfterEach
  void clearTheTenant() {
    TenantContext.clear();
  }

  @Test
  void aConnectionComesFromThePoolOfTheCurrentTenantLoggedInAsItsOwnRole() throws SQLException {
    TenantContext.setCurrentTenant("t1");

    final Connection connection = this.dataSource.getConnection();

    assertNotNull(connection);
    assertEquals(1, this.pools.poolOf("t1").connectionsHanded.get());
    assertEquals("t_t1", this.pools.poolOf("t1").credentials.user());
    assertEquals("pw-t1", this.pools.poolOf("t1").credentials.password());
    assertEquals(java.util.List.of("t1@db1:5432"), this.pools.created);
  }

  @Test
  void eachTenantUsesAPoolOfItsOwn() throws SQLException {
    TenantContext.setCurrentTenant("t1");
    this.dataSource.getConnection();
    TenantContext.setCurrentTenant("t2");
    this.dataSource.getConnection();

    assertEquals(1, this.pools.poolOf("t1").connectionsHanded.get());
    assertEquals(1, this.pools.poolOf("t2").connectionsHanded.get());
    assertEquals(2, this.pools.created.size());
  }

  @Test
  void theTenantIsLookedUpAndAdmittedOnlyForItsFirstConnection() throws SQLException {
    TenantContext.setCurrentTenant("t1");

    this.dataSource.getConnection();
    this.dataSource.getConnection();
    this.dataSource.getConnection();

    assertEquals(1, this.admissions.get());
    assertEquals(3, this.pools.poolOf("t1").connectionsHanded.get());
  }

  @Test
  void withNoTenantInTheContextNothingIsConnected() {
    final IllegalStateException failure = assertThrows(IllegalStateException.class, () -> this.dataSource.getConnection());

    assertTrue(failure.getMessage().contains("No tenant context"));
    assertTrue(this.pools.created.isEmpty());
  }

  @Test
  void aTenantThatIsNotActiveGetsNoConnection() {
    TenantContext.setCurrentTenant("t3");

    assertThrows(TenantDomainException.class, () -> this.dataSource.getConnection());

    assertTrue(this.pools.created.isEmpty());
    assertEquals(0, this.admissions.get());
  }

  @Test
  void anUnknownTenantIsNotFound() {
    TenantContext.setCurrentTenant("ghost");

    assertThrows(ResourceNotFoundException.class, () -> this.dataSource.getConnection());

    assertTrue(this.pools.created.isEmpty());
  }

  @Test
  void aTenantTheAdmissionRefusesIsRefusedWithTheSameAnswer() {
    TenantContext.setCurrentTenant("t1");
    this.refusal = new TenantSchemaOutdatedException(Duration.ofSeconds(30));

    final TenantSchemaOutdatedException thrown =
        assertThrows(TenantSchemaOutdatedException.class, () -> this.dataSource.getConnection());

    assertSame(this.refusal, thrown);
    assertTrue(this.pools.created.isEmpty());
  }

  @Test
  void anUnexpectedFailureIsWrappedAndNamesTheTenant() {
    TenantContext.setCurrentTenant("t1");
    this.refusal = new IllegalStateException("vault unreachable");

    final DataAccessResourceFailureException failure =
        assertThrows(DataAccessResourceFailureException.class, () -> this.dataSource.getConnection());

    assertTrue(failure.getMessage().contains("t1"));
    assertSame(this.refusal, failure.getCause());
  }

  @Test
  void aPoolClosedUnderTheRequestIsReplacedOnce() throws SQLException {
    TenantContext.setCurrentTenant("t1");
    this.dataSource.getConnection();
    final FakePools.FakePool first = this.pools.poolOf("t1");
    first.beforeConnecting = () -> this.manager.evict("t1");

    final Connection connection = this.dataSource.getConnection();

    assertNotNull(connection);
    assertTrue(first.closed);
    assertEquals(2, this.pools.created.size());
    assertEquals(1, this.pools.poolOf("t1").connectionsHanded.get());
    assertEquals(2, this.admissions.get());
  }

  @Test
  void aRealConnectionFailureIsNotRetried() {
    TenantContext.setCurrentTenant("t1");
    final SQLException down = new SQLException("connection refused");
    assertThrows(SQLException.class, () -> {
      this.dataSource.getConnection();
      this.pools.poolOf("t1").failNext = down;
      this.dataSource.getConnection();
    });

    assertEquals(1, this.pools.created.size());
    assertEquals(1, this.admissions.get());
  }

  @Test
  void aConnectionWithItsOwnCredentialsIsNotOffered() {
    TenantContext.setCurrentTenant("t1");

    assertThrows(SQLFeatureNotSupportedException.class, () -> this.dataSource.getConnection("someone", "else"));

    assertTrue(this.pools.created.isEmpty());
  }

  private static Tenant active(final String id) {
    return TenantObjects.provisioning(id, "s1").toBuilder().status(TenantStatus.ACTIVE).provisioningStep(null).build();
  }
}
