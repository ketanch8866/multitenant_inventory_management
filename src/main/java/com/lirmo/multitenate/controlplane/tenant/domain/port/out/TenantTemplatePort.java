package com.lirmo.multitenate.controlplane.tenant.domain.port.out;

import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaVersion;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TemplateBuild;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantTemplate;

import java.util.Optional;

/**
 * Ready-made tenant databases on a shard. A new tenant database can be copied from one of them in a fraction of the time
 * it takes to replay every tenant migration. A template is never changed once it is finished: a new schema version gets
 * a new template, so a copy in progress never meets a half-migrated source.
 */
public interface TenantTemplatePort {

  /** The newest finished template on the shard whose schema is not newer than {@code version}, if there is one. */
  Optional<TenantTemplate> newestReadyUpTo(Shard shard, SchemaVersion version);

  /** Makes sure a finished template of exactly {@code version} exists on the shard, building it if it does not. */
  TemplateBuild ensure(Shard shard, SchemaVersion version);

  /**
   * Drops the finished templates that this schema {@code version} no longer needs: of those not newer than it, all but
   * the newest {@code keep}. Newer ones are left alone, because an instance running newer code may be copying from
   * them. Returns how many it dropped.
   */
  int retire(Shard shard, SchemaVersion version, int keep);
}
