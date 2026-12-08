package com.lirmo.multitenate.controlplane.tenant.infrastructure.provisioning;

import com.lirmo.multitenate.testsupport.PostgresTestSupport;
import com.lirmo.multitenate.testsupport.TenantFixtures;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The slot counter of a shard against a real PostgreSQL: the last slot goes to exactly one of the sign-ups racing for it. */
class JdbcShardCapacityIT {

  private final DataSource master = PostgresTestSupport.newDatabase("master");
  private final JdbcShardCapacity capacity;

  JdbcShardCapacityIT() {
    Flyway.configure().dataSource(this.master).locations("classpath:db/migration/master").load().migrate();
    this.capacity = new JdbcShardCapacity(this.master);
  }

  @Test
  void fiftySignUpsRacingForTenSlotsGetExactlyTenAndTheCounterSaysSo() throws Exception {
    final String shard = shardWithRoomFor(10, "ACTIVE");
    final ExecutorService pool = Executors.newFixedThreadPool(50);
    final CountDownLatch start = new CountDownLatch(1);
    final List<Future<Boolean>> signUps = new ArrayList<>();
    for (int i = 0; i < 50; i++) {
      signUps.add(pool.submit(() -> {
        start.await();
        return this.capacity.tryReserve(shard);
      }));
    }
    start.countDown();
    int granted = 0;
    for (final Future<Boolean> signUp : signUps) {
      if (signUp.get(60, TimeUnit.SECONDS)) {
        granted++;
      }
    }
    pool.shutdown();

    assertEquals(10, granted);
    assertEquals(10, count(shard));
  }

  @Test
  void aShardThatIsNotActiveGivesNoSlot() {
    assertFalse(this.capacity.tryReserve(shardWithRoomFor(10, "DRAINING")));
    assertFalse(this.capacity.tryReserve(shardWithRoomFor(10, "FULL")));
  }

  @Test
  void anUnknownShardGivesNoSlot() {
    assertFalse(this.capacity.tryReserve("no-such-shard"));
  }

  @Test
  void everySlotTakenMovesTheVersionOnSoAStaleJpaSaveFailsInsteadOfOverwritingTheCount() {
    final String shard = shardWithRoomFor(10, "ACTIVE");

    assertTrue(this.capacity.tryReserve(shard));
    assertTrue(this.capacity.tryReserve(shard));

    assertEquals(2, version(shard));
  }

  @Test
  void aSlotIsKeptOnlyIfTheCallersTransactionCommits() {
    final String shard = shardWithRoomFor(10, "ACTIVE");
    final TransactionTemplate transaction = new TransactionTemplate(new DataSourceTransactionManager(this.master));

    transaction.executeWithoutResult(status -> {
      assertTrue(this.capacity.tryReserve(shard));
      status.setRollbackOnly();
    });
    assertEquals(0, count(shard));

    transaction.executeWithoutResult(status -> assertTrue(this.capacity.tryReserve(shard)));
    assertEquals(1, count(shard));
  }

  private String shardWithRoomFor(final int slots, final String status) {
    final String id = TenantFixtures.insertShard(this.master, PostgresTestSupport.host(), PostgresTestSupport.port());
    JdbcClient.create(this.master)
        .sql("UPDATE shards SET max_tenants = :slots, status = :status WHERE id = :id")
        .param("slots", slots)
        .param("status", status)
        .param("id", id)
        .update();
    return id;
  }

  private int count(final String shard) {
    return JdbcClient.create(this.master).sql("SELECT current_tenant_count FROM shards WHERE id = :id")
        .param("id", shard).query(Integer.class).single();
  }

  private long version(final String shard) {
    return JdbcClient.create(this.master).sql("SELECT version FROM shards WHERE id = :id")
        .param("id", shard).query(Long.class).single();
  }
}
