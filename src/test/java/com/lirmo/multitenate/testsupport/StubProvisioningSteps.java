package com.lirmo.multitenate.testsupport;

import com.lirmo.multitenate.controlplane.tenant.domain.model.DbName;
import com.lirmo.multitenate.controlplane.tenant.domain.model.ProvisioningStep;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantAdminBootstrapPort;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantProvisioningPort;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** The three provisioning steps as a script: each call is written down, and a step can be told to fail. */
public final class StubProvisioningSteps implements TenantProvisioningPort, TenantAdminBootstrapPort {

  private final List<String> journal = new ArrayList<>();
  private final Map<ProvisioningStep, RuntimeException> failures = new EnumMap<>(ProvisioningStep.class);

  /** Makes the step throw the error from now on; null makes it work again. */
  public void failOn(final ProvisioningStep step, final RuntimeException error) {
    if (error == null) {
      this.failures.remove(step);
    } else {
      this.failures.put(step, error);
    }
  }

  public List<String> journal() {
    return this.journal;
  }

  @Override
  public void createDatabase(final DbName dbName, final Shard shard) {
    this.journal.add("createDatabase " + dbName.getValue() + "@" + shard.getHost());
    throwIfFailing(ProvisioningStep.CREATE_DATABASE);
  }

  @Override
  public void migrateSchema(final String tenantId, final DbName dbName, final Shard shard) {
    this.journal.add("migrateSchema " + tenantId);
    throwIfFailing(ProvisioningStep.MIGRATE_SCHEMA);
  }

  @Override
  public void bootstrapAdminUser(
      final String tenantId, final DbName dbName, final String username, final String email,
      final String fullName, final String passwordHash) {
    this.journal.add("seedAdmin " + tenantId + " " + username);
    throwIfFailing(ProvisioningStep.SEED_ADMIN);
  }

  private void throwIfFailing(final ProvisioningStep step) {
    final RuntimeException error = this.failures.get(step);
    if (error != null) {
      throw error;
    }
  }
}
