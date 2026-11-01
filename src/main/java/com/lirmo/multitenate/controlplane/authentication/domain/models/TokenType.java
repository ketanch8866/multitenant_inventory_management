//package com.lirmo.multitenate.controlplane.authentication.domain.models;
//
//
//import com.lirmo.multitenate.controlplane.authentication.configuration.JwtProperties;
//
//import java.time.Duration;
//
//public enum TokenType {
//  ACCESS("access"),
//  REFRESH("refresh");
//
//  private final String claimValue;
//
//  TokenType(final String claimValue) {
//    this.claimValue = claimValue;
//  }
//
//  /**
//   * Value of the {@code token_use} claim; a token is only accepted where its type matches.
//   */
//  public String claimValue() {
//    return this.claimValue;
//  }
//
//  public Duration expirationOf(final JwtProperties properties) {
//    return this == ACCESS
//        ? properties.accessTokenExpiration()
//        : properties.refreshTokenExpiration();
//  }
//}
