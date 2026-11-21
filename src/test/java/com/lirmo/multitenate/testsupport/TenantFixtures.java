package com.lirmo.multitenate.testsupport;

import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Rows for the master database, with just enough in them to satisfy its constraints.
 */
public final class TenantFixtures {

  private static final AtomicInteger SEQUENCE = new AtomicInteger();

  private TenantFixtures() {
  }

  public static String insertShard(final DataSource master, final String host, final int port) {
    final String id = UUID.randomUUID().toString();
    JdbcClient.create(master).sql("""
            INSERT INTO shards (id, shard_key, host, port, status, max_tenants, current_tenant_count,
                                created_at, created_by, version, deleted)
            VALUES (:id, :key, :host, :port, 'ACTIVE', 200, 0, now(), 'it', 0, FALSE)
            """)
        .param("id", id)
        .param("key", "it-shard-" + id.substring(0, 8))
        .param("host", host)
        .param("port", port)
        .update();
    return id;
  }

  public static String insertTenant(
      final DataSource master, final String shardId, final String dbName, final String status, final boolean deleted) {
    final String id = UUID.randomUUID().toString();
    final int n = SEQUENCE.incrementAndGet();
    JdbcClient.create(master).sql("""
            INSERT INTO tenants (id, company_name, company_code, email, slug, db_name, status, shard_id,
                                 admin_full_name, admin_email, admin_username, admin_password,
                                 created_at, created_by, version, provisioning_attempts, deleted)
            VALUES (:id, :name, :code, :email, :slug, :db, :status, :shard,
                    'IT Admin', :adminEmail, :adminUser, 'x',
                    now(), 'it', 0, 0, :deleted)
            """)
        .param("id", id)
        .param("name", "IT Company " + n)
        .param("code", "it-code-" + n)
        .param("email", "it-" + n + "@example.test")
        .param("slug", "it-slug-" + n)
        .param("db", dbName)
        .param("status", status)
        .param("shard", shardId)
        .param("adminEmail", "it-admin-" + n + "@example.test")
        .param("adminUser", "it-admin-" + n)
        .param("deleted", deleted)
        .update();
    return id;
  }

  /**
   * A product inside a tenant database. Returns its id.
   */
  public static String insertProduct(final DataSource tenantDatabase, final String tenantId) {
    final String id = UUID.randomUUID().toString();
    JdbcClient.create(tenantDatabase).sql("""
            INSERT INTO products (id, tenant_id, name, reference, alert_threshold, price,
                                  version, created_at, created_by, deleted)
            VALUES (:id, :tenantId, 'Bolt', :reference, 0, 1.00, 0, now(), 'it', FALSE)
            """)
        .param("id", id)
        .param("tenantId", tenantId)
        .param("reference", "REF-" + id)
        .update();
    return id;
  }

  /**
   * A ledger row written straight into the table, the way old data got there. Returns its id.
   */
  public static String insertMovement(
      final DataSource tenantDatabase, final String tenantId, final String productId, final String type,
      final int quantity, final boolean deleted) {
    final String id = UUID.randomUUID().toString();
    JdbcClient.create(tenantDatabase).sql("""
            INSERT INTO stock_movements (id, tenant_id, type_mvt, quantity, date_mvt, product_id, idempotency_key,
                                         version, created_at, created_by, deleted)
            VALUES (:id, :tenantId, :type, :quantity, current_date, :productId, :key, 0, now(), 'it', :deleted)
            """)
        .param("id", id)
        .param("tenantId", tenantId)
        .param("type", type)
        .param("quantity", quantity)
        .param("productId", productId)
        .param("key", "seed-" + id)
        .param("deleted", deleted)
        .update();
    return id;
  }
}
