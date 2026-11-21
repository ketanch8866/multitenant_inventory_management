package com.lirmo.multitenate.controlplane.tenant.infrastructure.schema;

import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaMigrationPolicy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TenantSchemaConfig {

  @Bean
  public SchemaMigrationPolicy schemaMigrationPolicy(final TenantSchemaProperties properties) {
    return new SchemaMigrationPolicy(
        properties.parallelism(), properties.baseBackoff(), properties.maxBackoff(), properties.retryAfter());
  }
}
