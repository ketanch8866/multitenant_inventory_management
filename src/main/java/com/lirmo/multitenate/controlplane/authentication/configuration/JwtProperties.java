package com.lirmo.multitenate.controlplane.authentication.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;
import java.time.Duration;

@Builder
@Validated
@ConfigurationProperties(prefix = "app.jwt")

public record JwtProperties(

    @NotBlank
    String privateKeyPath,

    @NotBlank
    String publicKeyPath,

    @NotNull
    Duration accessTokenExpiration,

    @NotNull
    Duration refreshTokenExpiration

) {
}
