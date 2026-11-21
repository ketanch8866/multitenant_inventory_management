package com.lirmo.multitenate.controlplane.tenant.infrastructure.access;

import com.lirmo.multitenate.controlplane.tenant.domain.port.out.DbPasswordGenerator;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Base64;

/** 256 random bits as URL-safe base64: 43 characters, none of which needs escaping in SQL or a URL. */
@Component
public class SecureRandomDbPasswordGenerator implements DbPasswordGenerator {

  private final SecureRandom random = new SecureRandom();

  @Override
  public String next() {
    final byte[] bytes = new byte[32];
    this.random.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }
}
