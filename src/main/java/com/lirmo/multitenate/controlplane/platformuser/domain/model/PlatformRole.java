package com.lirmo.multitenate.controlplane.platformuser.domain.model;

import lombok.Getter;


@Getter
public enum PlatformRole {

  ROLE_PLATFORM_ADMIN("Platform Administrator");

  private final String label;

  PlatformRole(String label) {
    this.label = label;
  }

  public String getAuthority() {
    return name();
  }

}