package com.lirmo.multitenate.controlplane.authentication.constants;

import lombok.experimental.UtilityClass;

@UtilityClass
public class JwtClaimNames {

  public static final String TENANT_ID = "tenant_id";
  public static final String ROLES = "roles";
  public static final String PRINCIPAL_TYPE = "principal_type";
  public static final String TOKEN_USE = "token_use";


}