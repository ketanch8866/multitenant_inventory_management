package com.lirmo.multitenate.controlplane.authentication.application.service.support;


import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.regex.Pattern;

/**
 * Creates refresh tokens and turns them into the only form that is stored.
 */
@Component
public class RefreshTokenCodec {

  private static final int TOKEN_BYTES = 32;
  // 32 bytes (256 bits) as unpadded base64url
  private static final int ENCODED_LENGTH = 43;
  private static final Pattern WELL_FORMED = Pattern.compile("[A-Za-z0-9_-]{" + ENCODED_LENGTH + "}");

  private final SecureRandom secureRandom = new SecureRandom();

  public String newToken() {
    final byte[] bytes = new byte[TOKEN_BYTES];
    this.secureRandom.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  /**
   * Cheap shape check so garbage from the network is refused before it is hashed or looked up.
   */
  public boolean isWellFormed(final String rawToken) {
    return rawToken != null && WELL_FORMED.matcher(rawToken).matches();
  }

  /**
   * Lowercase hex SHA-256. Unsalted on purpose: the input is 256 random bits, so there is nothing to brute-force.
   */
  public String hash(final String rawToken) {
    try {
      final MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
    } catch (final NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is required of every Java platform", e);
    }
  }
}