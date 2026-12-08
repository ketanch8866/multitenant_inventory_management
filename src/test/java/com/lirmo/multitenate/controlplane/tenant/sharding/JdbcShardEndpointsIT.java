package com.lirmo.multitenate.controlplane.tenant.infrastructure.sharding;

import com.lirmo.multitenate.controlplane.tenant.domain.model.ShardEndpointChange;
import com.lirmo.multitenate.testsupport.PostgresTestSupport;
import com.lirmo.multitenate.testsupport.TenantFixtures;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Pointing a shard at another address against a real PostgreSQL and the real master schema. */
class JdbcShardEndpointsIT {

  private final DataSource master = PostgresTestSupport.newDatabase("master");
  private final JdbcShardEndpoints endpoints;

  JdbcShardEndpointsIT() {
    Flyway.configure().dataSource(this.master).locations("classpath:db/migration/master").load().migrate();
    this.endpoints = new JdbcShardEndpoints(this.master);
  }

  @Test
  void aShardTakesTheNewAddressAndKeepsItsStatusAndItsTenantCount() {
    final String key = newShard("postgres-shard01", 5432);
    update("UPDATE shards SET current_tenant_count = 7, status = 'DRAINING' WHERE shard_key = :key", key);

    assertEquals(ShardEndpointChange.CHANGED, this.endpoints.repoint(key, "localhost", 5433));

    assertEquals("localhost", text("host", key));
    assertEquals(5433, number("port", key));
    assertEquals("DRAINING", text("status", key));
    assertEquals(7, number("current_tenant_count", key));
  }

  @Test
  void everyChangeMovesTheVersionOnSoAStaleJpaSaveFailsInsteadOfOverwritingTheAddress() {
    final String key = newShard("postgres-shard01", 5432);

    this.endpoints.repoint(key, "localhost", 5433);
    this.endpoints.repoint(key, "localhost", 5444);

    assertEquals(2, number("version", key));
  }

  @Test
  void givingTheAddressTheShardAlreadyHasChangesNothing() {
    final String key = newShard("postgres-shard01", 5432);
    this.endpoints.repoint(key, "localhost", 5433);

    assertEquals(ShardEndpointChange.UNCHANGED, this.endpoints.repoint(key, "localhost", 5433));

    assertEquals(1, number("version", key));
  }

  @Test
  void aNewPortAloneIsAChange() {
    final String key = newShard("localhost", 5433);

    assertEquals(ShardEndpointChange.CHANGED, this.endpoints.repoint(key, "localhost", 5434));

    assertEquals(5434, number("port", key));
  }

  @Test
  void aKeyThatIsNotRegisteredChangesNothingAndLeavesTheOthersAlone() {
    final String key = newShard("postgres-shard01", 5432);

    assertEquals(ShardEndpointChange.UNKNOWN_SHARD, this.endpoints.repoint("no-such-shard", "localhost", 5433));

    assertEquals("postgres-shard01", text("host", key));
    assertEquals(0, number("version", key));
  }

  @Test
  void aShardThatWasRemovedCountsAsNotRegisteredAndIsLeftAlone() {
    final String key = newShard("postgres-shard01", 5432);
    update("UPDATE shards SET deleted = TRUE WHERE shard_key = :key", key);

    assertEquals(ShardEndpointChange.UNKNOWN_SHARD, this.endpoints.repoint(key, "localhost", 5433));

    assertEquals("postgres-shard01", text("host", key));
  }

  /** Returns the key of a new, active shard; its id is the fixture's business. */
  private String newShard(final String host, final int port) {
    final String id = TenantFixtures.insertShard(this.master, host, port);
    return JdbcClient.create(this.master).sql("SELECT shard_key FROM shards WHERE id = :id")
        .param("id", id).query(String.class).single();
  }

  private void update(final String sql, final String key) {
    JdbcClient.create(this.master).sql(sql).param("key", key).update();
  }

  private String text(final String column, final String key) {
    return JdbcClient.create(this.master).sql("SELECT " + column + " FROM shards WHERE shard_key = :key")
        .param("key", key).query(String.class).single();
  }

  private long number(final String column, final String key) {
    return JdbcClient.create(this.master).sql("SELECT " + column + " FROM shards WHERE shard_key = :key")
        .param("key", key).query(Long.class).single();
  }
}
