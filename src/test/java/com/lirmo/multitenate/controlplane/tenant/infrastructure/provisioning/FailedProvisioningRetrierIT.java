package com.lirmo.multitenate.controlplane.tenant.infrastructure.provisioning;

import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.RetryProvisioningUseCase;
import com.lirmo.multitenate.testsupport.PostgresTestSupport;
import com.lirmo.multitenate.testsupport.TenantFixtures;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.time.Duration;
import java.util.*;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Which failed tenants are retried, and when, against the real master schema.
 */
class FailedProvisioningRetrierIT {

  private static final String UPDATED_BY = "system:auto-retry";

  private final DataSource master = PostgresTestSupport.newDatabase("master");
  private final String shardId;
  private final RecordingRetry retry = new RecordingRetry();

  FailedProvisioningRetrierIT() {
    Flyway.configure().dataSource(this.master).locations("classpath:db/migration/master").load().migrate();
    this.shardId = TenantFixtures.insertShard(this.master, "localhost", 5432);
  }

  private static ProvisioningAutoRetryProperties properties(final boolean enabled, final int maxAttempts, final int batch) {
    return new ProvisioningAutoRetryProperties(
        enabled, maxAttempts, Duration.ofSeconds(60), batch, Duration.ZERO, Duration.ofSeconds(30));
  }

  private static String dbName() {
    return "tenant_" + UUID.randomUUID().toString().replace("-", "");
  }

  /**
   * A data source that fails the moment anybody asks it for a connection.
   */
  private static DataSource unreachableDatabase() {
    return (DataSource) java.lang.reflect.Proxy.newProxyInstance(
        FailedProvisioningRetrierIT.class.getClassLoader(), new Class<?>[]{DataSource.class},
        (proxy, method, args) -> {
          if ("getConnection".equals(method.getName())) {
            throw new UnsupportedOperationException("the database must not be touched");
          }
          return "toString".equals(method.getName()) ? "unreachable database" : null;
        });
  }

  @Test
  void aFailedTenantIsRetriedOnceItsWaitHasPassed() {
    final String tenant = failed(1, 120);

    retrier(true, 3, 10).retryFailedTenants();

    assertEquals(List.of(tenant + " by " + UPDATED_BY), this.retry.calls());
  }

  @Test
  void aFailedTenantStillInItsWaitIsLeftAlone() {
    failed(1, 30);

    retrier(true, 3, 10).retryFailedTenants();

    assertEquals(List.of(), this.retry.calls());
  }

  @Test
  void theWaitDoublesAfterEveryFailure() {
    failed(2, 90);                       // after a second failure it waits 2 x 60 s: not yet
    final String due = failed(2, 150);   // the same wait, long enough ago
    failed(3, 150);                      // after a third failure it waits 4 x 60 s: not yet

    retrier(true, 4, 10).retryFailedTenants();

    assertEquals(List.of(due + " by " + UPDATED_BY), this.retry.calls());
  }

  @Test
  void aTenantThatUsedItsAutomaticAttemptsIsLeftForAPerson() {
    failed(3, 3600);

    retrier(true, 3, 10).retryFailedTenants();

    assertEquals(List.of(), this.retry.calls());
  }

  @Test
  void onlyFailedTenantsThatAreStillWantedAreConsidered() {
    final String wanted = failed(1, 120);
    for (final String status : new String[]{"PROVISIONING", "ACTIVE", "SUSPENDED", "INACTIVE"}) {
      aged(TenantFixtures.insertTenant(this.master, this.shardId, dbName(), status, false), 1, 120);
    }
    aged(TenantFixtures.insertTenant(this.master, this.shardId, dbName(), "FAILED", true), 1, 120); // deleted

    retrier(true, 3, 10).retryFailedTenants();

    assertEquals(List.of(wanted + " by " + UPDATED_BY), this.retry.calls());
  }

  @Test
  void theLongestWaitingComeFirstAndNoMoreThanOneBatchAtATime() {
    final String middle = failed(1, 300);   // inserted in an order that is not the order they must come back in
    failed(1, 120);
    final String oldest = failed(1, 600);

    retrier(true, 3, 2).retryFailedTenants();

    assertEquals(List.of(oldest + " by " + UPDATED_BY, middle + " by " + UPDATED_BY), this.retry.calls());
  }

  @Test
  void aRetryThatIsRefusedDoesNotKeepTheOthersFromBeingTried() {
    final String refused = failed(1, 600);
    final String fine = failed(1, 300);
    this.retry.refuse(refused);

    retrier(true, 3, 10).retryFailedTenants();

    assertEquals(List.of(refused + " by " + UPDATED_BY, fine + " by " + UPDATED_BY), this.retry.calls());
  }

  @Test
  void doesNothingWhileSwitchedOffEvenIfTheDatabaseCannotBeReached() {
    final FailedProvisioningRetrier off = new FailedProvisioningRetrier(
        properties(false, 3, 10), this.retry, unreachableDatabase());

    off.retryFailedTenants(); // would throw if it asked the database anything

    assertEquals(List.of(), this.retry.calls());
  }

  private FailedProvisioningRetrier retrier(final boolean enabled, final int maxAttempts, final int batch) {
    return new FailedProvisioningRetrier(properties(enabled, maxAttempts, batch), this.retry, this.master);
  }

  /**
   * A FAILED tenant that has failed {@code attempts} times, the last one {@code secondsAgo} seconds ago.
   */
  private String failed(final int attempts, final int secondsAgo) {
    final String id = TenantFixtures.insertTenant(this.master, this.shardId, dbName(), "FAILED", false);
    aged(id, attempts, secondsAgo);
    return id;
  }

  private void aged(final String tenantId, final int attempts, final int secondsAgo) {
    JdbcClient.create(this.master).sql("""
        UPDATE tenants SET provisioning_attempts = :attempts,
               last_provisioning_attempt_at = now() - (:seconds * INTERVAL '1 second')
         WHERE id = :id
        """).param("attempts", attempts).param("seconds", secondsAgo).param("id", tenantId).update();
  }

  private static final class RecordingRetry implements RetryProvisioningUseCase {
    private final List<String> calls = new ArrayList<>();
    private final Set<String> refused = new HashSet<>();

    void refuse(final String tenantId) {
      this.refused.add(tenantId);
    }

    List<String> calls() {
      return this.calls;
    }

    @Override
    public Tenant retryProvisioning(final String tenantId, final String updatedBy) {
      this.calls.add(tenantId + " by " + updatedBy);
      if (this.refused.contains(tenantId)) {
        throw new IllegalStateException("cooldown");
      }
      return null;
    }
  }
}
