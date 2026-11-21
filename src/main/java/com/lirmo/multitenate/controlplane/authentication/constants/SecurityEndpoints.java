package com.lirmo.multitenate.controlplane.authentication.constants;

import lombok.experimental.UtilityClass;

@UtilityClass
public class SecurityEndpoints {

  public static final String[] PUBLIC_URLS = {
      "/api/v1/auth/login",
      "/api/v1/auth/refresh-token",
      "/api/v1/auth/logout",
      "/v3/api-docs/**",
      "/swagger-ui/**",
      "/swagger-ui.html",
      "/api/v1/platform/auth/login",
      "/api/v1/platform/auth/refresh",
      "/api/v1/platform/auth/logout",
      "/actuator/health/**",
  };
}
