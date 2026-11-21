package com.lirmo.multitenate.shared.crypto;

import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * AES-256-GCM with a fresh random 96-bit nonce per value. Keys come from configuration, so this protects against a
 * leaked database dump or backup, not against someone who can read the application's environment. A KMS or Vault
 * adapter can take this class's place behind {@link SecretCipher}.
 */
@Component
public class AesGcmSecretCipher implements SecretCipher {

  private static final int KEY_BYTES = 32;
  private static final int NONCE_BYTES = 12;
  private static final int TAG_BITS = 128;

  private final SecureRandom random = new SecureRandom();
  private final String activeKeyId;
  private final Map<String, SecretKeySpec> keys = new HashMap<>();

  public AesGcmSecretCipher(final CryptoProperties properties) {
    this.activeKeyId = properties.credentialsKeyId();
    this.keys.put(this.activeKeyId, toKey(properties.credentialsKeyId(), properties.credentialsKey()));
    if (isPresent(properties.previousCredentialsKey())) {
      if (!isPresent(properties.previousCredentialsKeyId())) {
        throw new SecretCryptoException("A previous key was given without an id");
      }
      if (this.keys.putIfAbsent(properties.previousCredentialsKeyId(),
          toKey(properties.previousCredentialsKeyId(), properties.previousCredentialsKey())) != null) {
        throw new SecretCryptoException("The previous key must have a different id than the active one");
      }
    }
  }

  @Override
  public Encrypted encrypt(final String plaintext, final String context) {
    final byte[] nonce = new byte[NONCE_BYTES];
    this.random.nextBytes(nonce);
    try {
      final Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.ENCRYPT_MODE, this.keys.get(this.activeKeyId), new GCMParameterSpec(TAG_BITS, nonce));
      cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
      final byte[] sealed = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
      final byte[] result = new byte[NONCE_BYTES + sealed.length];
      System.arraycopy(nonce, 0, result, 0, NONCE_BYTES);
      System.arraycopy(sealed, 0, result, NONCE_BYTES, sealed.length);
      return new Encrypted(this.activeKeyId, result);
    } catch (final GeneralSecurityException e) {
      throw new SecretCryptoException("Could not encrypt a secret", e);
    }
  }

  @Override
  public String decrypt(final Encrypted encrypted, final String context) {
    final SecretKeySpec key = this.keys.get(encrypted.keyId());
    if (key == null) {
      throw new SecretCryptoException("The secret was encrypted with a key that is not configured: " + encrypted.keyId());
    }
    final byte[] bytes = encrypted.bytes();
    if (bytes.length <= NONCE_BYTES) {
      throw new SecretCryptoException("The encrypted secret is too short to be valid");
    }
    try {
      final Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, Arrays.copyOfRange(bytes, 0, NONCE_BYTES)));
      cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
      return new String(cipher.doFinal(bytes, NONCE_BYTES, bytes.length - NONCE_BYTES), StandardCharsets.UTF_8);
    } catch (final GeneralSecurityException e) {
      throw new SecretCryptoException("The secret could not be decrypted: wrong key, wrong context or altered data", e);
    }
  }

  private static SecretKeySpec toKey(final String id, final String base64) {
    final byte[] raw;
    try {
      raw = Base64.getDecoder().decode(base64.trim());
    } catch (final IllegalArgumentException e) {
      throw new SecretCryptoException("Key '" + id + "' is not valid base64");
    }
    if (raw.length != KEY_BYTES) {
      throw new SecretCryptoException("Key '" + id + "' must be exactly " + KEY_BYTES + " bytes, got " + raw.length);
    }
    return new SecretKeySpec(raw, "AES");
  }

  private static boolean isPresent(final String value) {
    return value != null && !value.isBlank();
  }
}
