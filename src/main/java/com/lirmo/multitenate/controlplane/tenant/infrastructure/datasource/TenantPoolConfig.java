package com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Configuration
@EnableConfigurationProperties(TenantPoolCacheProperties.class)
public class TenantPoolConfig {

  /** Closing a pool can take a while; a virtual thread per closure keeps that off the requests. */
  @Bean(name = "tenantPoolCloser", destroyMethod = "close")
  public ExecutorService tenantPoolCloser() {
    return Executors.newVirtualThreadPerTaskExecutor();
  }
}
