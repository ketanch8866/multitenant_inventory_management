package com.lirmo.multitenate.configuration.tenantConfig;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class TenantContext {

  private static final ThreadLocal<String> CURRENT_TENANT = new ThreadLocal<>();
  private TenantContext() {

  }

  public static void setCurrentTenant(final String tenantId) {
    if (tenantId == null || tenantId.isBlank()) {
      throw new IllegalArgumentException("tenantId must not be null or blank");
    }
    log.debug("Tenant context set on thread [{}]: {}", Thread.currentThread().getName(), tenantId);
    CURRENT_TENANT.set(tenantId);
  }

  public static String getCurrentTenant() {
    return CURRENT_TENANT.get();
  }

  public static boolean isSet() {
    return CURRENT_TENANT.get() != null;
  }

  public static void clear() {
    final String tenantId = CURRENT_TENANT.get();
    if (tenantId != null) {
      log.debug("Tenant context cleared on thread [{}]: {}", Thread.currentThread().getName(), tenantId);
    }
    CURRENT_TENANT.remove();
  }
}