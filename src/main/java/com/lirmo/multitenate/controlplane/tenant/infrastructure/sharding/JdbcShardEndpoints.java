package com.lirmo.multitenate.controlplane.tenant.infrastructure.sharding;

import com.lirmo.multitenate.controlplane.tenant.domain.model.ShardEndpointChange;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.ShardEndpointPort;
import com.lirmo.multitenate.shared.transaction.ControlPlaneTransactional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;

/**
 * Plain JDBC on the master database. The method is its own control-plane transaction: the master pool has auto-commit
 * off, so a write outside a transaction would never be committed.
 */
@Repository
public class JdbcShardEndpoints implements ShardEndpointPort {

  private static final String UPDATED_BY = "system:shard-registry";

  /**
   * Only a row whose endpoint differs is written, so starting again with the same settings writes nothing, and two
   * instances starting together with the same settings cannot both count as having changed it. The version bump keeps
   * JPA honest.
   */
  private static final String REPOINT_SQL = """
      UPDATE shards
         SET host = :host, port = :port, version = version + 1, updated_at = now(), updated_by = :updatedBy
       WHERE shard_key = :key AND deleted = FALSE AND (host <> :host OR port <> :port)
      """;

  private static final String REGISTERED_SQL =
      "SELECT EXISTS (SELECT 1 FROM shards WHERE shard_key = :key AND deleted = FALSE)";

  private final JdbcClient jdbc;

  public JdbcShardEndpoints(@Qualifier("masterDataSource") final DataSource masterDataSource) {
    this.jdbc = JdbcClient.create(masterDataSource);
  }

  @Override
  @ControlPlaneTransactional
  public ShardEndpointChange repoint(final String shardKey, final String host, final int port) {
    final int written = this.jdbc.sql(REPOINT_SQL)
        .param("host", host)
        .param("port", port)
        .param("key", shardKey)
        .param("updatedBy", UPDATED_BY)
        .update();
    if (written == 1) {
      return ShardEndpointChange.CHANGED;
    }
    return isRegistered(shardKey) ? ShardEndpointChange.UNCHANGED : ShardEndpointChange.UNKNOWN_SHARD;
  }

  private boolean isRegistered(final String shardKey) {
    return this.jdbc.sql(REGISTERED_SQL).param("key", shardKey).query(Boolean.class).single();
  }
}
