package com.lirmo.multitenate.controlplane.authentication.web.controller;

import com.lirmo.multitenate.controlplane.authentication.constants.SecurityEndpoints;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.annotation.Annotation;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The auth controllers sit behind the public URL list, so anything they map is reachable without a token. These tests
 * make adding an endpoint there (as the public registration endpoint once was) a deliberate, reviewed change.
 */
class PublicAuthEndpointsTest {

  private static Set<String> mappedPathsOf(final Class<?> controller) {
    final String prefix = controller.getAnnotation(RequestMapping.class).value()[0];
    return Arrays.stream(controller.getDeclaredMethods())
        .flatMap(method -> Arrays.stream(method.getAnnotations()))
        .flatMap(PublicAuthEndpointsTest::pathsOf)
        .map(path -> prefix + path)
        .collect(Collectors.toSet());
  }

  /**
   * Reads {@code value} and {@code path} of any *Mapping annotation; an annotation without a path maps the root.
   */
  private static Stream<String> pathsOf(final Annotation annotation) {
    final Class<? extends Annotation> type = annotation.annotationType();
    if (!type.getSimpleName().endsWith("Mapping")) {
      return Stream.empty();
    }
    try {
      final String[] values = (String[]) type.getMethod("value").invoke(annotation);
      final String[] paths = (String[]) type.getMethod("path").invoke(annotation);
      final Set<String> all = Stream.concat(Arrays.stream(values), Arrays.stream(paths)).collect(Collectors.toSet());
      return all.isEmpty() ? Stream.of("") : all.stream();
    } catch (final ReflectiveOperationException e) {
      throw new IllegalStateException("Cannot read the mapping of " + annotation, e);
    }
  }

  @Test
  void tenantAuthControllerMapsOnlyLoginRefreshAndLogout() {
    assertEquals(Set.of("/api/v1/auth/login", "/api/v1/auth/refresh-token", "/api/v1/auth/logout"),
        mappedPathsOf(AuthController.class));
  }

  @Test
  void platformAuthControllerMapsOnlyLoginRefreshAndLogout() {
    assertEquals(Set.of("/api/v1/platform/auth/login", "/api/v1/platform/auth/refresh", "/api/v1/platform/auth/logout"),
        mappedPathsOf(PlatformAuthController.class));
  }

  @Test
  void everyAuthEndpointIsPublicAndNothingElseUnderAuthIs() {
    final Set<String> controllerPaths = new HashSet<>(mappedPathsOf(AuthController.class));
    controllerPaths.addAll(mappedPathsOf(PlatformAuthController.class));

    final Set<String> publicAuthPaths = Arrays.stream(SecurityEndpoints.PUBLIC_URLS)
        .filter(url -> url.contains("/auth/"))
        .collect(Collectors.toSet());

    assertEquals(controllerPaths, publicAuthPaths);
  }
}
