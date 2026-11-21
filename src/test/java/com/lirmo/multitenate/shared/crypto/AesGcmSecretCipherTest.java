package com.lirmo.multitenate.shared.crypto;

import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AesGcmSecretCipherTest {

  private static final String KEY_1 = randomKey();
  private static final String KEY_2 = randomKey();

  private final AesGcmSecretCipher cipher = new AesGcmSecretCipher(new CryptoProperties("k1", KEY_1, null, null));

  @Test
  void whatWasEncryptedDecryptsToTheSameText() {
    final SecretCipher.Encrypted encrypted = this.cipher.encrypt("s3cr3t-Passw0rd_-", "tenant-1");

    assertEquals("s3cr3t-Passw0rd_-", this.cipher.decrypt(encrypted, "tenant-1"));
  }

  @Test
  void theCiphertextIsMarkedWithTheKeyThatMadeIt() {
    assertEquals("k1", this.cipher.encrypt("x", "tenant-1").keyId());
  }

  @Test
  void theCiphertextDoesNotContainThePlaintext() {
    final String secret = "a-very-recognisable-secret-value";

    final byte[] bytes = this.cipher.encrypt(secret, "tenant-1").bytes();

    assertFalse(new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1).contains(secret));
  }

  @Test
  void encryptingTheSameTextTwiceGivesDifferentCiphertexts() {
    final SecretCipher.Encrypted first = this.cipher.encrypt("same", "tenant-1");
    final SecretCipher.Encrypted second = this.cipher.encrypt("same", "tenant-1");

    assertNotEquals(first, second);
  }

  @Test
  void aValueEncryptedForOneTenantDoesNotDecryptAsAnother() {
    final SecretCipher.Encrypted encrypted = this.cipher.encrypt("secret", "tenant-1");

    assertThrows(SecretCryptoException.class, () -> this.cipher.decrypt(encrypted, "tenant-2"));
  }

  @Test
  void alteredCiphertextIsRejected() {
    final byte[] bytes = this.cipher.encrypt("secret", "tenant-1").bytes();
    bytes[bytes.length - 1] ^= 0x01;

    assertThrows(SecretCryptoException.class,
        () -> this.cipher.decrypt(new SecretCipher.Encrypted("k1", bytes), "tenant-1"));
  }

  @Test
  void aCiphertextTooShortToBeValidIsRejected() {
    assertThrows(SecretCryptoException.class,
        () -> this.cipher.decrypt(new SecretCipher.Encrypted("k1", new byte[5]), "tenant-1"));
  }

  @Test
  void aKeyThatIsNotConfiguredIsRejected() {
    final SecretCipher.Encrypted encrypted = this.cipher.encrypt("secret", "tenant-1");

    assertThrows(SecretCryptoException.class,
        () -> this.cipher.decrypt(new SecretCipher.Encrypted("k9", encrypted.bytes()), "tenant-1"));
  }

  @Test
  void aWrongKeyWithTheRightNameCannotDecrypt() {
    final SecretCipher.Encrypted encrypted = this.cipher.encrypt("secret", "tenant-1");
    final AesGcmSecretCipher other = new AesGcmSecretCipher(new CryptoProperties("k1", KEY_2, null, null));

    assertThrows(SecretCryptoException.class, () -> other.decrypt(encrypted, "tenant-1"));
  }

  @Test
  void afterAKeyChangeTheOldKeyStillDecryptsAndNewValuesUseTheNewKey() {
    final SecretCipher.Encrypted old = this.cipher.encrypt("secret", "tenant-1");
    final AesGcmSecretCipher rotated = new AesGcmSecretCipher(new CryptoProperties("k2", KEY_2, "k1", KEY_1));

    assertEquals("secret", rotated.decrypt(old, "tenant-1"));
    assertEquals("k2", rotated.encrypt("secret", "tenant-1").keyId());
  }

  @Test
  void keysThatAreNotThirtyTwoBytesOfBase64AreRefused() {
    assertThrows(SecretCryptoException.class,
        () -> new AesGcmSecretCipher(new CryptoProperties("k1", Base64.getEncoder().encodeToString(new byte[16]), null, null)));
    assertThrows(SecretCryptoException.class, () -> new AesGcmSecretCipher(new CryptoProperties("k1", "not base64 !!", null, null)));
  }

  @Test
  void aPreviousKeyNeedsItsOwnIdAndMustDifferFromTheActiveOne() {
    assertThrows(SecretCryptoException.class, () -> new AesGcmSecretCipher(new CryptoProperties("k1", KEY_1, " ", KEY_2)));
    assertThrows(SecretCryptoException.class, () -> new AesGcmSecretCipher(new CryptoProperties("k1", KEY_1, "k1", KEY_2)));
  }

  @Test
  void blankPreviousKeySettingsMeanThereIsNoPreviousKey() {
    final AesGcmSecretCipher alone = new AesGcmSecretCipher(new CryptoProperties("k1", KEY_1, "", ""));

    assertTrue(alone.decrypt(alone.encrypt("secret", "t"), "t").equals("secret"));
  }

  @Test
  void theEncryptedValueKeepsItsOwnCopyOfTheBytes() {
    final byte[] source = {1, 2, 3};
    final SecretCipher.Encrypted encrypted = new SecretCipher.Encrypted("k1", source);
    source[0] = 99;
    encrypted.bytes()[1] = 99;

    assertTrue(Arrays.equals(new byte[] {1, 2, 3}, encrypted.bytes()));
  }

  private static String randomKey() {
    final byte[] key = new byte[32];
    new SecureRandom().nextBytes(key);
    return Base64.getEncoder().encodeToString(key);
  }
}
