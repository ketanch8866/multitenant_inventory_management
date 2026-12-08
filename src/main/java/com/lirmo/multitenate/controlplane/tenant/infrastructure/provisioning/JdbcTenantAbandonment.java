package com.lirmo.multitenate.controlplane.tenant.infrastructure.provisioning;

import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantAbandonmentPort;
import com.lirmo.multitenate.shared.transaction.ControlPlaneTransactional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;

/**
 * Plain JDBC on the master database. The users are soft-deleted like everywhere else, with the version moved on so a
 * stale JPA save cannot bring them back, and the slot is given back only while the count is above zero.
 */
@Repository
public class JdbcTenantAbandonment implements TenantAbandonmentPort {

  private static final String FORGET_CREDENTIALS_SQL = "DELETE FROM tenant_db_credentials WHERE tenant_id = :tenantId";
  private static final String FORGET_SCHEMA_STATE_SQL = "DELETE FROM tenant_schema_state WHERE tenant_id = :tenantId";
  private static final String FORGET_USERS_SQL = """
      UPDATE users SET deleted = TRUE, updated_at = now(), version = version + 1
       WHERE tenant_id = :tenantId AND deleted = FALSE
      """;
  private static final String RELEASE_SLOT_SQL = """
      UPDATE shards SET current_tenant_count = current_tenant_count - 1, version = version + 1, updated_at = now()
       WHERE id = :shardId AND current_tenant_count > 0
      """;

  private final JdbcClient jdbc;

  public JdbcTenantAbandonment(@Qualifier("masterDataSource") final DataSource masterDataSource) {
    this.jdbc = JdbcClient.create(masterDataSource);
  }

  @Override
  @ControlPlaneTransactional
  public void forget(final String tenantId, final String shardId) {
    this.jdbc.sql(FORGET_CREDENTIALS_SQL).param("tenantId", tenantId).update();
    this.jdbc.sql(FORGET_SCHEMA_STATE_SQL).param("tenantId", tenantId).update();
    this.jdbc.sql(FORGET_USERS_SQL).param("tenantId", tenantId).update();
    this.jdbc.sql(RELEASE_SLOT_SQL).param("shardId", shardId).update();
  }
}
