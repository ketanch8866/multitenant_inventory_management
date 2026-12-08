package com.lirmo.multitenate.controlplane.tenant.infrastructure.provisioning;

import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaVersion;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.access.JdbcTenantCredentialRepository;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.schema.JdbcTenantSchemaStateRepository;
import com.lirmo.multitenate.shared.crypto.SecretCipher;
import com.lirmo.multitenate.testsupport.PostgresTestSupport;
import com.lirmo.multitenate.testsupport.TenantFixtures;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The master-database half of giving up on a tenant, against a real PostgreSQL: it touches that tenant and no other. */
class JdbcTenantAbandonmentIT {

  private final DataSource master = PostgresTestSupport.newDatabase("master");
  private final String shardId;
  private final JdbcTenantAbandonment abandonment;

  JdbcTenantAbandonmentIT() {
    Flyway.configure().dataSource(this.master).locations("classpath:db/migration/master").load().migrate();
    this.shardId = TenantFixtures.insertShard(this.master, PostgresTestSupport.host(), PostgresTestSupport.port());
    this.abandonment = new JdbcTenantAbandonment(this.master);
  }

  @Test
  void forgettingDeletesTheCredentialsAndSchemaStateOfThatTenantOnly() {
    final String a = tenantWithEverything();
    final String b = tenantWithEverything();

    this.abandonment.forget(a, this.shardId);

    assertEquals(0, count("tenant_db_credentials", a));
    assertEquals(0, count("tenant_schema_state", a));
    assertEquals(1, count("tenant_db_credentials", b));
    assertEquals(1, count("tenant_schema_state", b));
  }

  @Test
  void forgettingSoftDeletesTheUsersOfThatTenantAndMovesTheirVersionOn() {
    final String a = tenantWithEverything();
    final String b = tenantWithEverything();

    this.abandonment.forget(a, this.shardId);

    assertEquals(0, count("users WHERE deleted = FALSE AND", a));
    assertEquals(1, count("users WHERE deleted = TRUE AND", a));
    assertEquals(1, count("users WHERE deleted = FALSE AND", b));
    final long version = JdbcClient.create(this.master).sql("SELECT version FROM users WHERE tenant_id = :id")
        .param("id", a).query(Long.class).single();
    assertEquals(1L, version);
  }

  @Test
  void forgettingGivesTheSlotBackButNeverGoesBelowZero() {
    final String a = tenantWithEverything();
    setCount(3);

    this.abandonment.forget(a, this.shardId);
    assertEquals(2, slots());

    setCount(0);
    this.abandonment.forget(a, this.shardId);
    assertEquals(0, slots());
  }

  @Test
  void allOfItHappensTogetherOrNotAtAll() {
    final String a = tenantWithEverything();
    setCount(3);
    final TransactionTemplate transaction = new TransactionTemplate(new DataSourceTransactionManager(this.master));

    transaction.executeWithoutResult(status -> {
      this.abandonment.forget(a, this.shardId);
      status.setRollbackOnly();
    });

    assertEquals(1, count("tenant_db_credentials", a));
    assertEquals(1, count("tenant_schema_state", a));
    assertEquals(1, count("users WHERE deleted = FALSE AND", a));
    assertEquals(3, slots());
  }

  private String tenantWithEverything() {
    final String id = TenantFixtures.insertTenant(this.master, this.shardId,
        "tenant_" + UUID.randomUUID().toString().replace("-", ""), "FAILED", false);
    new JdbcTenantCredentialRepository(this.master).save(id, "t_x", new SecretCipher.Encrypted("k1", new byte[] {1, 2, 3}), Instant.now());
    new JdbcTenantSchemaStateRepository(this.master).recordMigrated(id, SchemaVersion.of("2"), Instant.now());
    JdbcClient.create(this.master).sql("""
        INSERT INTO users (id, tenant_id, email, username, password, first_name, last_name, created_at, created_by, version, deleted)
        VALUES (:userId, :id, 'admin@x.test', 'admin', 'hash', 'Ada', 'Admin', now(), 'it', 0, FALSE)
        """).param("userId", UUID.randomUUID().toString()).param("id", id).update();
    return id;
  }

  private int count(final String tableAndCondition, final String tenantId) {
    final String sql = tableAndCondition.contains("WHERE")
        ? "SELECT count(*) FROM " + tableAndCondition + " tenant_id = :id"
        : "SELECT count(*) FROM " + tableAndCondition + " WHERE tenant_id = :id";
    return JdbcClient.create(this.master).sql(sql).param("id", tenantId).query(Integer.class).single();
  }

  private void setCount(final int value) {
    JdbcClient.create(this.master).sql("UPDATE shards SET current_tenant_count = :value WHERE id = :id")
        .param("value", value).param("id", this.shardId).update();
  }

  private int slots() {
    return JdbcClient.create(this.master).sql("SELECT current_tenant_count FROM shards WHERE id = :id")
        .param("id", this.shardId).query(Integer.class).single();
  }
}
