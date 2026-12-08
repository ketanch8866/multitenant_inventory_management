package com.lirmo.multitenate;

import com.lirmo.multitenate.controlplane.authentication.configuration.JwtProperties;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.access.TenantAccessProperties;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.access.TenantRotationProperties;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantDatasourceProperties;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantPoolProperties;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.provisioning.ProvisioningAutoRetryProperties;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.provisioning.TenantProvisioningProperties;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.schema.TenantSchemaProperties;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.sharding.ShardRegistryProperties;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.template.TenantTemplateProperties;
import com.lirmo.multitenate.shared.crypto.CryptoProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableJpaAuditing
@EnableScheduling
@EnableConfigurationProperties({JwtProperties.class, TenantDatasourceProperties.class, TenantSchemaProperties.class,
    TenantAccessProperties.class, TenantRotationProperties.class, TenantPoolProperties.class, TenantProvisioningProperties.class, CryptoProperties.class,
    ShardRegistryProperties.class, ProvisioningAutoRetryProperties.class, TenantTemplateProperties.class})
public class Application {

  public static void main(String[] args) {
    SpringApplication.run(Application.class, args);
  }

}
