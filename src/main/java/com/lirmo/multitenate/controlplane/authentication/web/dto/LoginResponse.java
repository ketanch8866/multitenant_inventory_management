package com.lirmo.multitenate.controlplane.authentication.web.dto;


public record LoginResponse(
    String accessToken,
    String refreshToken,
    UserSummary user
) {
  public static LoginResponse bearer(final String accessToken, final String refreshToken,final UserSummary user) {
    return new LoginResponse(accessToken, refreshToken, user);
  }
}
