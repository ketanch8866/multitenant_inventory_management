package com.lirmo.multitenate.configuration.tenantConfig;


import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.stereotype.Component;

@Component
public class SpringCurrentTenantIdentifierResolver implements CurrentTenantIdentifierResolver<String> {

  private static final String NO_TENANT_MARKER = "none";

  @Override
  public String resolveCurrentTenantIdentifier() {
    final String tenantId = TenantContext.getCurrentTenant();
    return tenantId != null ? tenantId : NO_TENANT_MARKER;
  }

  @Override
  public boolean validateExistingCurrentSessions() {
    return true;
  }
}