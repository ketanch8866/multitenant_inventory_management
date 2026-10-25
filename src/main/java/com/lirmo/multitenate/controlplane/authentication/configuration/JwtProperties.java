package com.lirmo.multitenate.controlplane.authentication.configuration;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Builder
@Validated
@ConfigurationProperties(prefix = "app.jwt")

public record JwtProperties(

    @NotBlank
    String privateKeyPem,

    @NotBlank
    String publicKeyPem,

    @NotNull
    Duration accessTokenExpiration,

    @NotNull
    Duration refreshTokenExpiration

) {

  /**
   * A stolen access token must stop working quickly, so a longer lifetime is a startup error, not a warning.
   */
  public static final Duration MAX_ACCESS_TOKEN_EXPIRATION = Duration.ofMinutes(15);

  public JwtProperties {
    if (accessTokenExpiration != null
        && (accessTokenExpiration.isZero()
        || accessTokenExpiration.isNegative()
        || accessTokenExpiration.compareTo(MAX_ACCESS_TOKEN_EXPIRATION) > 0)) {
      throw new IllegalArgumentException(
          "app.jwt.access-token-expiration must be greater than zero and at most %s, but was %s"
              .formatted(MAX_ACCESS_TOKEN_EXPIRATION, accessTokenExpiration));
    }
  }
}
