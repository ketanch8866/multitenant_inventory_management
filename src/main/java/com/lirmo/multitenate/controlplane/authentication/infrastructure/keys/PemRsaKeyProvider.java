package com.lirmo.multitenate.controlplane.authentication.infrastructure.keys;

import com.lirmo.multitenate.controlplane.authentication.domain.port.out.RsaKeyProvider;
import com.lirmo.multitenate.controlplane.authentication.configuration.JwtProperties;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

@Component
@RequiredArgsConstructor
@Slf4j
public class PemRsaKeyProvider implements RsaKeyProvider {

  private static final String PRIVATE_KEY_HEADER = "-----BEGIN PRIVATE KEY-----";
  private static final String PRIVATE_KEY_FOOTER = "-----END PRIVATE KEY-----";
  private static final String PUBLIC_KEY_HEADER = "-----BEGIN PUBLIC KEY-----";
  private static final String PUBLIC_KEY_FOOTER = "-----END PUBLIC KEY-----";
  private static final String RSA_ALGORITHM = "RSA";

  private final JwtProperties jwtProperties;

  private PrivateKey privateKey;
  private PublicKey publicKey;

  @PostConstruct
  void init() {
    try {
      this.privateKey = loadPrivateKey(this.jwtProperties.privateKeyPath());
      this.publicKey = loadPublicKey(this.jwtProperties.publicKeyPath());
      log.info("RSA key pair loaded successfully");
    } catch (final Exception e) {
      throw new IllegalStateException("Error loading RSA key pair", e);
    }
  }

  @Override
  public PrivateKey privateKey() {
    return this.privateKey;
  }

  @Override
  public PublicKey publicKey() {
    return this.publicKey;
  }

  private PrivateKey loadPrivateKey(final String path) throws Exception {
    final String pem = readClasspathResource(path);
    final String base64 = stripPemHeaders(pem, PRIVATE_KEY_HEADER, PRIVATE_KEY_FOOTER);
    final byte[] decoded = Base64.getDecoder().decode(base64);
    final PKCS8EncodedKeySpec keySpec = new PKCS8EncodedKeySpec(decoded);
    return KeyFactory.getInstance(RSA_ALGORITHM).generatePrivate(keySpec);
  }

  private PublicKey loadPublicKey(final String path) throws Exception {
    final String pem = readClasspathResource(path);
    final String base64 = stripPemHeaders(pem, PUBLIC_KEY_HEADER, PUBLIC_KEY_FOOTER);
    final byte[] decoded = Base64.getDecoder().decode(base64);
    final X509EncodedKeySpec keySpec = new X509EncodedKeySpec(decoded);
    return KeyFactory.getInstance(RSA_ALGORITHM).generatePublic(keySpec);
  }

  private String readClasspathResource(final String path) throws Exception {
    try (final InputStream is = PemRsaKeyProvider.class.getClassLoader().getResourceAsStream(path)) {
      if (is == null) {
        throw new IllegalStateException("Key resource not found on classpath: " + path);
      }
      return new String(is.readAllBytes());
    }
  }


  private String stripPemHeaders(final String pem, final String header, final String footer) {
    return pem
        .replace(header, "")
        .replace(footer, "")
        .replaceAll("\\s", "");
  }
}