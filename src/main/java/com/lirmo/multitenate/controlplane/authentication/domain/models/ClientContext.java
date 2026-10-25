package com.lirmo.multitenate.controlplane.authentication.domain.models;

/**
 * Where a request came from, kept with a refresh token for later investigation. Never null, always bounded.
 */
public record ClientContext(String ip, String userAgent) {

  public static final ClientContext UNKNOWN = new ClientContext("", "");

  private static final int MAX_IP_LENGTH = 45;
  private static final int MAX_USER_AGENT_LENGTH = 512;

  public ClientContext {
    ip = bounded(ip, MAX_IP_LENGTH);
    userAgent = bounded(userAgent, MAX_USER_AGENT_LENGTH);
  }

  private static String bounded(final String value, final int maxLength) {
    if (value == null) {
      return "";
    }
    return value.length() <= maxLength ? value : value.substring(0, maxLength);
  }
}