package com.lirmo.multitenate.controlplane.tenant.application.usecases;

import com.lirmo.multitenate.controlplane.tenant.infrastructure.provisioning.TenantProvisioningRunner;
import org.junit.jupiter.api.Test;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The bug this design replaces: one transaction around the whole provisioning rolled back its own FAILED record, so a
 * failed tenant stayed PROVISIONING for ever. The steps, and the thing that calls them, must stay outside any
 * transaction; each write the queue makes is its own.
 */
class ProvisioningRunsOutsideTransactionsTest {

  @Test
  void theProvisionerIsNotWrappedInATransaction() {
    assertEquals(List.of(), transactionAnnotationsOn(TenantProvisioner.class));
  }

  @Test
  void theWorkerThatCallsTheProvisionerIsNotWrappedInOneEither() {
    assertEquals(List.of(), transactionAnnotationsOn(TenantProvisioningRunner.class));
  }

  private static List<String> transactionAnnotationsOn(final Class<?> type) {
    final List<String> found = new ArrayList<>();
    for (final Annotation annotation : type.getAnnotations()) {
      note(found, type.getSimpleName(), annotation);
    }
    for (final Method method : type.getDeclaredMethods()) {
      for (final Annotation annotation : method.getAnnotations()) {
        note(found, type.getSimpleName() + "." + method.getName(), annotation);
      }
    }
    return found;
  }

  private static void note(final List<String> found, final String where, final Annotation annotation) {
    if (annotation.annotationType().getSimpleName().contains("Transactional")) {
      found.add(where + " has @" + annotation.annotationType().getSimpleName());
    }
  }
}
