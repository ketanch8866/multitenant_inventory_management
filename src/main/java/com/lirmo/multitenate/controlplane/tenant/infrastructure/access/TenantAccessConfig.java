package com.lirmo.multitenate.controlplane.tenant.infrastructure.access;

import com.lirmo.multitenate.controlplane.tenant.domain.model.RotationPolicy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TenantAccessConfig {

  @Bean
  public RotationPolicy rotationPolicy(final TenantRotationProperties properties) {
    return properties.policy();
  }
}
