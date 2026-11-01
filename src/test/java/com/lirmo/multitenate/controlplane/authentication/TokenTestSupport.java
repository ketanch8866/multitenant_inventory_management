package com.lirmo.multitenate.controlplane.authentication;

import com.lirmo.multitenate.controlplane.authentication.application.service.JwtTokenService;
import com.lirmo.multitenate.controlplane.authentication.configuration.JwtProperties;
import com.lirmo.multitenate.controlplane.authentication.domain.port.out.RsaKeyProvider;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.time.Duration;

/** Fixtures for the JWT tests: real RSA keys and a real {@link JwtTokenService}. No Spring context, no database. */
public final class TokenTestSupport {

  private static final int TEST_KEY_BITS = 2048;

  private TokenTestSupport() {
  }

  public static KeyPair newKeyPair() {
    try {
      final KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
      generator.initialize(TEST_KEY_BITS);
      return generator.generateKeyPair();
    } catch (final NoSuchAlgorithmException e) {
      throw new IllegalStateException("RSA is not available in this JVM", e);
    }
  }

  public static JwtProperties properties() {
    return JwtProperties.builder()
        .privateKeyPem("not-used-by-unit-tests")
        .publicKeyPem("not-used-by-unit-tests")
        .accessTokenExpiration(Duration.ofMinutes(15))
        .refreshTokenExpiration(Duration.ofDays(30))
        .build();
  }

  public static JwtTokenService tokenService(final KeyPair keys) {
    final RsaKeyProvider provider = new RsaKeyProvider() {
      @Override
      public PrivateKey privateKey() {
        return keys.getPrivate();
      }

      @Override
      public PublicKey publicKey() {
        return keys.getPublic();
      }
    };
    return new JwtTokenService(properties(), provider);
  }
}
