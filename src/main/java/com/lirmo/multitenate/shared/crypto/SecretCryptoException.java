package com.lirmo.multitenate.shared.crypto;

/** Encrypting or decrypting a secret failed. The message never contains the secret. */
public final class SecretCryptoException extends RuntimeException {

  public SecretCryptoException(final String message) {
    super(message);
  }

  public SecretCryptoException(final String message, final Throwable cause) {
    super(message, cause);
  }
}
