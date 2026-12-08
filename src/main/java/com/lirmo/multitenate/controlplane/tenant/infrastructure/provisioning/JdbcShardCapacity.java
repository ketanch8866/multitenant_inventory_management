package com.lirmo.multitenate.controlplane.tenant.infrastructure.provisioning;

import com.lirmo.multitenate.controlplane.tenant.domain.port.out.ShardCapacityPort;
import com.lirmo.multitenate.shared.transaction.ControlPlaneTransactional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;

@Repository
public class JdbcShardCapacity implements ShardCapacityPort {

  /** One statement decides, so two sign-ups racing for the last slot cannot both get it. The version bump keeps JPA honest. */
  private static final String RESERVE_SQL = """
      UPDATE shards
         SET current_tenant_count = current_tenant_count + 1, version = version + 1, updated_at = now()
       WHERE id = :id AND status = 'ACTIVE' AND current_tenant_count < max_tenants
      """;

  private final JdbcClient jdbc;

  public JdbcShardCapacity(@Qualifier("masterDataSource") final DataSource masterDataSource) {
    this.jdbc = JdbcClient.create(masterDataSource);
  }

  @Override
  @ControlPlaneTransactional
  public boolean tryReserve(final String shardId) {
    return this.jdbc.sql(RESERVE_SQL).param("id", shardId).update() == 1;
  }
}
