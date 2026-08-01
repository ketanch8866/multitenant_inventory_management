package com.lirmo.multitenate.controlplane.authentication.constants;

import lombok.experimental.UtilityClass;

@UtilityClass
public class SecurityEndpoints {

  public static final String[] PUBLIC_URLS = {
      "/api/v1/auth/**",
      "/v3/api-docs/**",
      "/swagger-ui/**",
      "/swagger-ui.html",
      "/api/v1/platform/auth/**",
  };
}
