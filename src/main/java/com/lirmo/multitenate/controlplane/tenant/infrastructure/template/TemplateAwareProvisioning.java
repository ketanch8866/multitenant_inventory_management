package com.lirmo.multitenate.controlplane.tenant.infrastructure.template;

import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantTemplate;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.RequiredSchemaVersionProvider;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantProvisioningPort;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantTemplatePort;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.adapter.AdminConnectionFactory;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.adapter.JdbcTenantProvisioningAdapter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;

/**
 * Creates a tenant database as a copy of a ready-made template when there is one, and otherwise leaves the work to the
 * plain adapter, which stays the one that migrates, so the schema step still checks that the database is at the right
 * version. A copy that has the history of every migration needs nothing from that step but a quick look. Anything that
 * goes wrong with a template is a reason to fall back, never a reason to fail the tenant.
 */
@Primary
@Component
@RequiredArgsConstructor
@Slf4j
public class TemplateAwareProvisioning implements TenantProvisioningPort {

  private static final String MAINTENANCE_DATABASE = "postgres";
  private static final String DATABASE_EXISTS_SQL = "SELECT 1 FROM pg_database WHERE datname = ?";

  private final JdbcTenantProvisioningAdapter plain;
  private final TenantTemplatePort templates;
  private final RequiredSchemaVersionProvider requiredVersion;
  private final AdminConnectionFactory admin;
  private final TenantTemplateProperties properties;

  @Override
  public void createDatabase(final DbName dbName, final Shard shard) {
    if (this.properties.enabled() && copyFromTemplate(dbName, shard)) {
      return;
    }
    this.plain.createDatabase(dbName, shard);
  }

  @Override
  public void migrateSchema(final String tenantId, final DbName dbName, final Shard shard) {
    this.plain.migrateSchema(tenantId, dbName, shard);
  }

  /** True when the database exists afterwards, copied now or there already; false when the plain way should run. */
  private boolean copyFromTemplate(final DbName dbName, final Shard shard) {
    try {
      final Optional<TenantTemplate> template =
          this.templates.newestReadyUpTo(shard, this.requiredVersion.required());
      if (template.isEmpty()) {
        log.info("No ready template on shard [{}], so '{}' is created the plain way", shard.getShardKey(), dbName.getValue());
        return false;
      }
      try (Connection connection = this.admin.openConnection(shard.getHost(), shard.getPort(), MAINTENANCE_DATABASE)) {
        connection.setAutoCommit(true); // CREATE DATABASE cannot run inside a transaction
        if (databaseExists(connection, dbName)) {
          log.info("Database '{}' already exists on shard [{}], skipping CREATE DATABASE (idempotent retry)",
              dbName.getValue(), shard.getShardKey());
          return true;
        }
        try (Statement statement = connection.createStatement()) {
          statement.execute(copySql(dbName, template.get()));
        }
      }
      log.info("Created database '{}' on shard [{}] as a copy of template '{}' (schema {})",
          dbName.getValue(), shard.getShardKey(), template.get().dbName(), template.get().version());
      return true;
    } catch (final SQLException | RuntimeException e) {
      log.warn("Copying a template failed on shard [{}], so '{}' is created the plain way: {}",
          shard.getShardKey(), dbName.getValue(), e.toString());
      return false;
    }
  }

  private String copySql(final DbName dbName, final TenantTemplate template) {
    return "CREATE DATABASE \"%s\" TEMPLATE \"%s\"%s"
        .formatted(dbName.getValue(), template.dbName(), this.properties.strategyClause());
  }

  private boolean databaseExists(final Connection connection, final DbName dbName) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(DATABASE_EXISTS_SQL)) {
      statement.setString(1, dbName.getValue());
      try (ResultSet resultSet = statement.executeQuery()) {
        return resultSet.next();
      }
    }
  }
}
