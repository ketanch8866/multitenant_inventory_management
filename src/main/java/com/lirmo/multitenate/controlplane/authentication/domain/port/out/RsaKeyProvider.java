package com.lirmo.multitenate.controlplane.authentication.domain.port.out;

import java.security.PrivateKey;
import java.security.PublicKey;

public interface RsaKeyProvider {
  PrivateKey privateKey();
  PublicKey publicKey();
}
