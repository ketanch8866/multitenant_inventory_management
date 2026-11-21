package com.lirmo.multitenate.controlplane.tenant.application.usecases.support;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantSchemaOutdatedException;
import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaMigrationPolicy;
import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaVersion;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.RequiredSchemaVersionProvider;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantSchemaStateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Fail closed: a tenant whose database is behind the schema this code needs, or whose version nobody has recorded,
 * does not get a connection pool. A tenant that is ahead (a rolled-back deploy) is fine.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TenantSchemaGate {

  private final TenantSchemaStateRepository states;
  private final RequiredSchemaVersionProvider requiredVersion;
  private final SchemaMigrationPolicy policy;

  public void requireCurrent(final String tenantId) {
    final SchemaVersion required = this.requiredVersion.required();
    final Optional<SchemaVersion> actual = this.states.findVersion(tenantId);
    if (actual.isPresent() && actual.get().compareTo(required) >= 0) {
      return;
    }
    log.warn("Request blocked, tenant schema is behind - tenantId: {}, required: {}, recorded: {}",
        tenantId, required, actual.map(SchemaVersion::toString).orElse("none"));
    throw new TenantSchemaOutdatedException(this.policy.retryAfter());
  }
}
