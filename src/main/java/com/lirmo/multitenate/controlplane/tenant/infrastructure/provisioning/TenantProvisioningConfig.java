package com.lirmo.multitenate.controlplane.tenant.infrastructure.provisioning;

import com.lirmo.multitenate.controlplane.tenant.domain.model.ProvisioningPolicy;
import com.lirmo.multitenate.controlplane.tenant.domain.model.ProvisioningWorkerId;
import com.lirmo.multitenate.shared.id.IdGenerator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.InetAddress;
import java.net.UnknownHostException;

@Configuration
public class TenantProvisioningConfig {

  private static final int HOST_NAME_LENGTH = 40;

  @Bean
  public ProvisioningPolicy provisioningPolicy(final TenantProvisioningProperties properties) {
    return properties.policy();
  }

  /** Host name for whoever reads the leases, and a fresh id so two instances on one host stay apart. */
  @Bean
  public ProvisioningWorkerId provisioningWorkerId(final IdGenerator ids) {
    return new ProvisioningWorkerId(hostName() + "-" + ids.newId());
  }

  private static String hostName() {
    try {
      final String name = InetAddress.getLocalHost().getHostName();
      return name.length() > HOST_NAME_LENGTH ? name.substring(0, HOST_NAME_LENGTH) : name;
    } catch (final UnknownHostException e) {
      return "unknown-host";
    }
  }
}
