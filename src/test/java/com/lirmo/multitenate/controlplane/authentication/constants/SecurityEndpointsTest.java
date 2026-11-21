package com.lirmo.multitenate.controlplane.authentication.constants;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityEndpointsTest {

  @Test
  void authenticationEndpointsArePublicOneByOne() {
    final Set<String> authPaths = Arrays.stream(SecurityEndpoints.PUBLIC_URLS)
        .filter(url -> url.contains("/auth/"))
        .collect(Collectors.toSet());

    assertEquals(Set.of(
        "/api/v1/auth/login",
        "/api/v1/auth/refresh-token",
        "/api/v1/auth/logout",
        "/api/v1/platform/auth/login",
        "/api/v1/platform/auth/refresh",
        "/api/v1/platform/auth/logout"), authPaths);
  }

  @Test
  void noApiPathIsPublicThroughAWildcard() {
    final List<String> wildcardApiPaths = Arrays.stream(SecurityEndpoints.PUBLIC_URLS)
        .filter(url -> url.startsWith("/api/") && url.contains("*"))
        .toList();

    assertTrue(wildcardApiPaths.isEmpty(), "wildcard public API paths: " + wildcardApiPaths);
  }

  @Test
  void endingAllSessionsRequiresALogin() {
    final List<String> publicSessionPaths = Arrays.stream(SecurityEndpoints.PUBLIC_URLS)
        .filter(url -> url.contains("sessions"))
        .toList();

    assertTrue(publicSessionPaths.isEmpty(), "public session paths: " + publicSessionPaths);
  }
}
