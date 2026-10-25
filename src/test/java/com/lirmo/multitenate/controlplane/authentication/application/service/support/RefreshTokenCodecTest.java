package com.lirmo.multitenate.controlplane.authentication.application.service.support;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefreshTokenCodecTest {

  private final RefreshTokenCodec codec = new RefreshTokenCodec();

  @Test
  void tokensAre43CharacterBase64UrlStrings() {
    final String token = this.codec.newToken();

    assertEquals(43, token.length());
    assertTrue(token.matches("[A-Za-z0-9_-]+"));
    assertTrue(this.codec.isWellFormed(token));
  }

  @Test
  void tokensDoNotRepeat() {
    final Set<String> tokens = new HashSet<>();

    for (int i = 0; i < 1_000; i++) {
      tokens.add(this.codec.newToken());
    }

    assertEquals(1_000, tokens.size());
  }

  @Test
  void hashIsLowercaseHexSha256() {
    // FIPS 180-2 test vector for the message "abc"
    assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", this.codec.hash("abc"));
  }

  @Test
  void onlyTheIssuedShapeIsWellFormed() {
    assertFalse(this.codec.isWellFormed(null));
    assertFalse(this.codec.isWellFormed(""));
    assertFalse(this.codec.isWellFormed("short"));
    assertFalse(this.codec.isWellFormed("a".repeat(44)));
    assertFalse(this.codec.isWellFormed("a".repeat(42) + "+"));
    assertFalse(this.codec.isWellFormed("a".repeat(42) + " "));
    assertTrue(this.codec.isWellFormed("a".repeat(43)));
  }
}
