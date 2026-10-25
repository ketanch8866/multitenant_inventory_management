package com.lirmo.multitenate.configuration.tenantConfig;

import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;

@Slf4j
public final class TenantContext {

  private static final ThreadLocal<String> CURRENT_TENANT = new ThreadLocal<>();
  private static final String MDC_TENANT_KEY = "tenantId";

  private TenantContext() {

  }

  public static String getCurrentTenant() {
    return CURRENT_TENANT.get();
  }

  public static void setCurrentTenant(final String tenantId) {
    if (tenantId == null || tenantId.isBlank()) {
      throw new IllegalArgumentException("tenantId must not be null or blank");
    }
    log.debug("Tenant context set on thread [{}]: {}", Thread.currentThread().getName(), tenantId);
    CURRENT_TENANT.set(tenantId);
    MDC.put(MDC_TENANT_KEY, tenantId); // every log line on this thread from here on carries tenantId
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
    MDC.remove(MDC_TENANT_KEY);
  }
}