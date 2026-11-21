package com.lirmo.multitenate.shared.crypto;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Keys are base64 of exactly 32 random bytes ({@code openssl rand -base64 32}). The previous key is only needed while
 * values encrypted with it are being re-encrypted; leave it empty otherwise.
 */
@Validated
@ConfigurationProperties(prefix = "app.crypto")
public record CryptoProperties(
    @DefaultValue("k1") @NotBlank String credentialsKeyId,
    @NotBlank String credentialsKey,
    String previousCredentialsKeyId,
    String previousCredentialsKey) {
}
