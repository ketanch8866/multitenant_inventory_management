package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Builds the pool of one tenant: logged in as the tenant's own role and labelled for whoever reads pg_stat_activity. */
@Component
@RequiredArgsConstructor
public class HikariPoolFactory implements PoolFactory {

  private static final String APPLICATION_NAME = "multitenate-data";

  private final TenantPoolProperties properties;
  private final TenantPoolCacheProperties cache;

  @Override
  public TenantPool create(final String tenantId, final TenantConnectionInfo info) {
    final HikariConfig config = new HikariConfig();
    config.setJdbcUrl("jdbc:postgresql://%s:%d/%s?ApplicationName=%s&prepareThreshold=%d".formatted(
        info.host(), info.port(), info.dbName().getValue(), APPLICATION_NAME, this.cache.prepareThreshold()));
    config.setUsername(info.credentials().user());
    config.setPassword(info.credentials().password());
    config.setDriverClassName(this.properties.driverClassName());
    config.setMaximumPoolSize(this.properties.maxPoolSizePerTenant());
    config.setMinimumIdle(0);
    config.setIdleTimeout(Duration.ofMinutes(5).toMillis());
    config.setConnectionTimeout(Duration.ofSeconds(10).toMillis());
    config.setLeakDetectionThreshold(Duration.ofSeconds(30).toMillis());
    config.setPoolName("tenant-" + tenantId);
    config.setAutoCommit(false);
    return new HikariTenantPool(new HikariDataSource(config));
  }
}
