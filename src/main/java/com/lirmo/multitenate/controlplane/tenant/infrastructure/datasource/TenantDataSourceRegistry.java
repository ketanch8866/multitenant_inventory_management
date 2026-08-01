package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;


@Component
@RequiredArgsConstructor
@Slf4j
public class TenantDataSourceRegistry {

  private final TenantDatasourceProperties properties;
  private final Map<String, DataSource> pools = new ConcurrentHashMap<>();

  public DataSource resolve(final String tenantId, final Supplier<DbName> dbNameSupplier) {
    return this.pools.computeIfAbsent(tenantId, key -> {
      final DataSource ds = buildDataSource(tenantId, dbNameSupplier.get());
      log.info("Created new connection pool for tenant [{}] (active pools now: {})",
          tenantId, this.pools.size() + 1);
      return ds;
    });
  }

  public void evict(final String tenantId) {
    final DataSource removed = this.pools.remove(tenantId);
    if (removed instanceof HikariDataSource hikari) {
      hikari.close();
      log.info("Evicted and closed connection pool for tenant [{}] (active pools now: {})",
          tenantId, this.pools.size());
    }
  }

  public int activePoolCount() {
    return this.pools.size();
  }

  private DataSource buildDataSource(final String tenantId, final DbName dbName) {
    final HikariConfig config = new HikariConfig();
    config.setJdbcUrl("jdbc:postgresql://%s:%d/%s".formatted(
        this.properties.host(), this.properties.port(), dbName.getValue()));
    config.setUsername(this.properties.adminUsername());
    config.setPassword(this.properties.adminPassword());
    config.setDriverClassName(this.properties.driverClassName());

    config.setMaximumPoolSize(this.properties.maxPoolSizePerTenant());
    config.setMinimumIdle(0);
    config.setIdleTimeout(Duration.ofMinutes(5).toMillis());
    config.setConnectionTimeout(Duration.ofSeconds(10).toMillis());
    config.setLeakDetectionThreshold(Duration.ofSeconds(30).toMillis());
    config.setPoolName("tenant-" + tenantId);
    config.setAutoCommit(false);
    return new HikariDataSource(config);
  }
}