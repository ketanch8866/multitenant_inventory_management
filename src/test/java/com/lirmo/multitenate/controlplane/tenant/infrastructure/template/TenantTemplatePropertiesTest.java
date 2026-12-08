package com.lirmo.multitenate.controlplane.tenant.infrastructure.template;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TenantTemplatePropertiesTest {

  private static final String PREFIX = "app.tenant.template";

  @Test
  void templatesAreOffUnlessSomeoneSwitchesThemOn() {
    final TenantTemplateProperties bound = bind(Map.of());

    assertFalse(bound.enabled());
    assertEquals(2, bound.keep());
    assertEquals("", bound.strategy());
    assertEquals("", bound.strategyClause());
    assertEquals(Duration.ofSeconds(20), bound.initialDelay());
    assertEquals(Duration.ofMinutes(10), bound.checkInterval());
  }

  @Test
  void theSettingsOfTheSettingsFileAreBound() {
    final TenantTemplateProperties bound = bind(Map.of(
        PREFIX + ".enabled", "true",
        PREFIX + ".keep", "3",
        PREFIX + ".strategy", "wal_log",
        PREFIX + ".initial-delay", "PT5S",
        PREFIX + ".check-interval", "PT1H"));

    assertTrue(bound.enabled());
    assertEquals(3, bound.keep());
    assertEquals("WAL_LOG", bound.strategy());
    assertEquals(" STRATEGY = WAL_LOG", bound.strategyClause());
    assertEquals(Duration.ofSeconds(5), bound.initialDelay());
    assertEquals(Duration.ofHours(1), bound.checkInterval());
  }

  @Test
  void anEmptyStrategyMeansTheServersOwnDefault() {
    final TenantTemplateProperties blank = new TenantTemplateProperties(true, 2, "   ", Duration.ZERO, Duration.ofMinutes(1));
    final TenantTemplateProperties missing = new TenantTemplateProperties(true, 2, null, Duration.ZERO, Duration.ofMinutes(1));

    assertEquals("", blank.strategyClause());
    assertEquals("", missing.strategyClause());
  }

  @Test
  void aStrategyTheServerDoesNotKnowIsRejected() {
    final IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> new TenantTemplateProperties(true, 2, "COPY", Duration.ZERO, Duration.ofMinutes(1)));

    assertTrue(e.getMessage().contains("COPY"));
  }

  @Test
  void keepingNoTemplateAtAllIsRejected() {
    assertThrows(IllegalArgumentException.class,
        () -> new TenantTemplateProperties(true, 0, "", Duration.ZERO, Duration.ofMinutes(1)));
  }

  @Test
  void aCheckIntervalThatIsNotPositiveIsRejected() {
    assertThrows(IllegalArgumentException.class,
        () -> new TenantTemplateProperties(true, 2, "", Duration.ZERO, Duration.ZERO));
    assertThrows(IllegalArgumentException.class,
        () -> new TenantTemplateProperties(true, 2, "", Duration.ZERO, Duration.ofSeconds(-1)));
  }

  @Test
  void aNegativeInitialDelayIsRejected() {
    assertThrows(IllegalArgumentException.class,
        () -> new TenantTemplateProperties(true, 2, "", Duration.ofSeconds(-1), Duration.ofMinutes(1)));
  }

  private static TenantTemplateProperties bind(final Map<String, String> settings) {
    return new Binder(new MapConfigurationPropertySource(settings)).bindOrCreate(PREFIX, TenantTemplateProperties.class);
  }
}
