package com.lirmo.multitenate.controlplane.authentication.web.support;

import com.lirmo.multitenate.controlplane.authentication.domain.models.ClientContext;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Turns a servlet request into the web-free {@link ClientContext} the application layer works with.
 */
public final class RequestClientContext {

  private RequestClientContext() {
  }

  /**
   * Behind a proxy {@code getRemoteAddr()} is the proxy until server.forward-headers-strategy is configured.
   */
  public static ClientContext of(final HttpServletRequest request) {
    return new ClientContext(request.getRemoteAddr(), request.getHeader("User-Agent"));
  }
}
