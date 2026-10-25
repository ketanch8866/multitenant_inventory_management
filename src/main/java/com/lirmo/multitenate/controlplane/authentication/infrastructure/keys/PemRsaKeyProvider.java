package com.lirmo.multitenate.controlplane.authentication.infrastructure.keys;

import com.lirmo.multitenate.controlplane.authentication.configuration.JwtProperties;
import com.lirmo.multitenate.controlplane.authentication.domain.port.out.RsaKeyProvider;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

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
      this.privateKey = parsePrivateKey(this.jwtProperties.privateKeyPem());
      this.publicKey = parsePublicKey(this.jwtProperties.publicKeyPem());
      log.info("RSA key pair loaded successfully from configured PEM content");
    } catch (final Exception e) {
      throw new IllegalStateException(
          "Error parsing RSA key pair from configuration. Expected full PEM content " +
              "(app.jwt.private-key-pem / app.jwt.public-key-pem, sourced from env vars) — not a file path.", e);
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

  private PrivateKey parsePrivateKey(final String pem) throws Exception {
    final String base64 = stripPemHeaders(pem, PRIVATE_KEY_HEADER, PRIVATE_KEY_FOOTER);
    final byte[] decoded = Base64.getDecoder().decode(base64);
    final PKCS8EncodedKeySpec keySpec = new PKCS8EncodedKeySpec(decoded);
    return KeyFactory.getInstance(RSA_ALGORITHM).generatePrivate(keySpec);
  }

  private PublicKey parsePublicKey(final String pem) throws Exception {
    final String base64 = stripPemHeaders(pem, PUBLIC_KEY_HEADER, PUBLIC_KEY_FOOTER);
    final byte[] decoded = Base64.getDecoder().decode(base64);
    final X509EncodedKeySpec keySpec = new X509EncodedKeySpec(decoded);
    return KeyFactory.getInstance(RSA_ALGORITHM).generatePublic(keySpec);
  }

  private String stripPemHeaders(final String pem, final String header, final String footer) {
    return pem
        .replace("\\n", "\n")
        .replace(header, "")
        .replace(footer, "")
        .replaceAll("\\s", "");
  }
}