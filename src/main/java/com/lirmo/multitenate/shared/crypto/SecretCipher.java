package com.lirmo.multitenate.shared.crypto;

import java.util.Arrays;
import java.util.Objects;

/**
 * Encrypts a small secret so it can sit in a database. {@code context} is bound into the ciphertext (as associated
 * data): a value encrypted for one tenant does not decrypt as another tenant's.
 */
public interface SecretCipher {

  /** Always uses the active key. */
  Encrypted encrypt(String plaintext, String context);

  /** Uses the key named in {@code encrypted}; fails closed on an unknown key, a wrong context or tampering. */
  String decrypt(Encrypted encrypted, String context);

  record Encrypted(String keyId, byte[] bytes) {

    public Encrypted {
      Objects.requireNonNull(keyId, "keyId");
      bytes = Arrays.copyOf(Objects.requireNonNull(bytes, "bytes"), bytes.length);
    }

    @Override
    public byte[] bytes() {
      return Arrays.copyOf(this.bytes, this.bytes.length);
    }

    @Override
    public boolean equals(final Object other) {
      return other instanceof Encrypted that && this.keyId.equals(that.keyId) && Arrays.equals(this.bytes, that.bytes);
    }

    @Override
    public int hashCode() {
      return 31 * this.keyId.hashCode() + Arrays.hashCode(this.bytes);
    }

    @Override
    public String toString() {
      return "Encrypted[keyId=" + this.keyId + ", " + this.bytes.length + " bytes]";
    }
  }
}
