package com.lirmo.multitenate.controlplane.authentication.configuration;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtPropertiesTest {

  @Test
  void fifteenMinutesIsTheLongestAllowedAccessTokenLifetime() {
    assertDoesNotThrow(() -> propertiesWith(Duration.ofMinutes(15)));
  }

  @Test
  void longerAccessTokenLifetimesAreRejectedAtStartup() {
    assertThrows(IllegalArgumentException.class, () -> propertiesWith(Duration.ofMinutes(16)));
    assertThrows(IllegalArgumentException.class, () -> propertiesWith(Duration.ofHours(1)));
  }

  @Test
  void zeroOrNegativeAccessTokenLifetimesAreRejected() {
    assertThrows(IllegalArgumentException.class, () -> propertiesWith(Duration.ZERO));
    assertThrows(IllegalArgumentException.class, () -> propertiesWith(Duration.ofMinutes(-1)));
  }

  private static JwtProperties propertiesWith(final Duration accessTokenExpiration) {
    return JwtProperties.builder()
        .privateKeyPem("not-used")
        .publicKeyPem("not-used")
        .accessTokenExpiration(accessTokenExpiration)
        .refreshTokenExpiration(Duration.ofDays(30))
        .build();
  }
}
