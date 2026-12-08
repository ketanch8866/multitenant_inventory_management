package com.lirmo.multitenate.controlplane.tenant.infrastructure.template;

import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaVersion;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Shard;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TemplateBuild;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.RequiredSchemaVersionProvider;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.ShardRepository;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantTemplatePort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Keeps every active shard supplied with a template of the schema version the running code needs: a few seconds after
 * startup, which is also right after a deploy that added a migration, and then on a slow timer in case a template was
 * lost. Every instance runs it; the build lock on the shard makes the others stand aside. One unreachable shard never
 * keeps the others from being served.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TenantTemplateRunner {

  private final TenantTemplateProperties properties;
  private final ShardRepository shards;
  private final TenantTemplatePort templates;
  private final RequiredSchemaVersionProvider requiredVersion;

  @Scheduled(initialDelayString = "${app.tenant.template.initial-delay:PT20S}",
      fixedDelayString = "${app.tenant.template.check-interval:PT10M}")
  public void maintainTemplates() {
    if (!this.properties.enabled()) {
      return;
    }
    final SchemaVersion version = this.requiredVersion.required();
    for (final Shard shard : this.shards.findAllActiveOrderedByLoad()) {
      maintain(shard, version);
    }
  }

  private void maintain(final Shard shard, final SchemaVersion version) {
    try {
      final TemplateBuild build = this.templates.ensure(shard, version);
      if (build == TemplateBuild.BUSY) {
        log.debug("Another instance is building the template for schema {} on shard [{}]", version, shard.getShardKey());
      }
      final int retired = this.templates.retire(shard, version, this.properties.keep());
      if (retired > 0) {
        log.info("Retired {} old template(s) on shard [{}]", retired, shard.getShardKey());
      }
    } catch (final RuntimeException e) {
      log.warn("Template upkeep failed on shard [{}], the plain way still works: {}", shard.getShardKey(), e.toString());
    }
  }
}
