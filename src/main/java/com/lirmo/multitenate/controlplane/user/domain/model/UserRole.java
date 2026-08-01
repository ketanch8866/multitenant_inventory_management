package com.lirmo.multitenate.controlplane.user.domain.model;

import lombok.Getter;

@Getter
public enum UserRole {

//  ROLE_PLATFORM_ADMIN("Platform Administrator"),
  ROLE_COMPANY_ADMIN("Company Administrator"),
  ROLE_ADMINISTRATOR("Administrator"),
  ROLE_USER("User"),
  ROLE_SALES_OPERATOR("Sales Operator");

  private final String label;

  UserRole(String label) {
    this.label = label;
  }

  public String getAuthority() {
    return name();
  }

}
