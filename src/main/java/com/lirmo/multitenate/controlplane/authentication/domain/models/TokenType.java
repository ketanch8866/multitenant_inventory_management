package com.lirmo.multitenate.controlplane.authentication.domain.models;


import com.lirmo.multitenate.controlplane.authentication.configuration.JwtProperties;

import java.time.Duration;

public enum TokenType {
  ACCESS,
  REFRESH;

 public  Duration expirationOf(final JwtProperties properties) {
    return this == ACCESS
        ? properties.accessTokenExpiration()
        : properties.refreshTokenExpiration();
  }
}
