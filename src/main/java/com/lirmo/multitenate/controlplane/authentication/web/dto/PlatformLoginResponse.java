package com.lirmo.multitenate.controlplane.authentication.web.dto;


public record PlatformLoginResponse(
    String accessToken,
    String refreshToken,
    PlatformUserSummary user
) {
  public static PlatformLoginResponse bearer(final String accessToken, final String refreshToken,final PlatformUserSummary user) {
    return new PlatformLoginResponse(accessToken, refreshToken, user);
  }
}