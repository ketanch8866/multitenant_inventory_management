package com.lirmo.multitenate.controlplane.tenant.infrastructure.provisioning;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ProvisioningAutoRetryPropertiesTest {

  private static final String PREFIX = "app.tenant.provisioning.auto-retry";

  private static ProvisioningAutoRetryProperties properties(
      final int maxAttempts, final Duration baseBackoff, final int batch, final Duration interval) {
    return new ProvisioningAutoRetryProperties(true, maxAttempts, baseBackoff, batch, Duration.ZERO, interval);
  }

  private static ProvisioningAutoRetryProperties bind(final Map<String, String> settings) {
    return new Binder(new MapConfigurationPropertySource(settings)).bindOrCreate(PREFIX, ProvisioningAutoRetryProperties.class);
  }

  @Test
  void retryingIsOffUnlessSomeoneSwitchesItOn() {
    final ProvisioningAutoRetryProperties bound = bind(Map.of());

    assertFalse(bound.enabled());
    assertEquals(3, bound.maxAttempts());
    assertEquals(Duration.ofMinutes(1), bound.baseBackoff());
    assertEquals(10, bound.batch());
    assertEquals(Duration.ofMinutes(1), bound.initialDelay());
    assertEquals(Duration.ofSeconds(30), bound.interval());
  }

  @Test
  void theSettingsOfTheSettingsFileAreBound() {
    final ProvisioningAutoRetryProperties bound = bind(Map.of(
        PREFIX + ".enabled", "true",
        PREFIX + ".max-attempts", "4",
        PREFIX + ".base-backoff", "PT30S",
        PREFIX + ".batch", "5",
        PREFIX + ".interval", "PT10S"));

    assertTrue(bound.enabled());
    assertEquals(4, bound.maxAttempts());
    assertEquals(Duration.ofSeconds(30), bound.baseBackoff());
    assertEquals(5, bound.batch());
    assertEquals(Duration.ofSeconds(10), bound.interval());
  }

  @Test
  void settingsThatCouldNeverWorkAreRejected() {
    assertThrows(IllegalArgumentException.class, () -> properties(0, Duration.ofMinutes(1), 10, Duration.ofSeconds(30)));
    assertThrows(IllegalArgumentException.class, () -> properties(3, Duration.ZERO, 10, Duration.ofSeconds(30)));
    assertThrows(IllegalArgumentException.class, () -> properties(3, Duration.ofMillis(500), 10, Duration.ofSeconds(30)));
    assertThrows(IllegalArgumentException.class, () -> properties(3, Duration.ofMinutes(1), 0, Duration.ofSeconds(30)));
    assertThrows(IllegalArgumentException.class, () -> properties(3, Duration.ofMinutes(1), 10, Duration.ZERO));
  }
}
