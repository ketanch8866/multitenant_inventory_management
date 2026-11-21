package com.lirmo.multitenate.controlplane.tenant.domain.model;

/** What a data-plane connection logs in with. The password never appears in logs or messages. */
public record TenantDbCredentials(String user, String password) {

  @Override
  public String toString() {
    return "TenantDbCredentials[user=" + this.user + ", password=***]";
  }
}
