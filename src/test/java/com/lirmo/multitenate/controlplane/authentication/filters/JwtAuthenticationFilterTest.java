package com.lirmo.multitenate.controlplane.authentication.filters;

import com.lirmo.multitenate.configuration.tenantConfig.TenantContext;
import com.lirmo.multitenate.controlplane.authentication.TokenTestSupport;
import com.lirmo.multitenate.controlplane.authentication.application.service.JwtTokenService;
import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims.PrincipalType;
import com.lirmo.multitenate.shared.exception.UnauthorizedException;
import io.jsonwebtoken.Jwts;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.security.KeyPair;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class JwtAuthenticationFilterTest {

  private static final KeyPair KEYS = TokenTestSupport.newKeyPair();
  private static final String TENANT_ID = "tenant-a";

  private final JwtTokenService tokenService = TokenTestSupport.tokenService(KEYS);
  private final List<Exception> resolvedExceptions = new ArrayList<>();
  private final HandlerExceptionResolver exceptionResolver = (request, response, handler, ex) -> {
    this.resolvedExceptions.add(ex);
    return null;
  };
  private final JwtAuthenticationFilter filter =
      new JwtAuthenticationFilter(this.tokenService, this.exceptionResolver);

  @AfterEach
  void clearThreadBoundState() {
    SecurityContextHolder.clearContext();
    TenantContext.clear();
  }

  @Test
  void aTokenMarkedAsRefreshMustNotAuthenticateApiCalls() throws Exception {
    // the format refresh tokens had before they became opaque: a signed JWT with token_use=refresh
    final String refreshToken = Jwts.builder()
        .id("jti-r")
        .subject("user-1")
        .issuer("lirmo-saas-app")
        .audience().add("multitenate-tenant-api").and()
        .claim("tenant_id", TENANT_ID)
        .claim("roles", "ROLE_USER")
        .claim("principal_type", "TENANT_USER")
        .claim("token_use", "refresh")
        .issuedAt(new Date())
        .expiration(new Date(System.currentTimeMillis() + 300_000))
        .signWith(KEYS.getPrivate(), Jwts.SIG.RS512)
        .compact();

    final Observed observed = performRequest(refreshToken);

    assertEquals(1, this.resolvedExceptions.size(), "a refresh token must be turned into an authentication error");
    assertInstanceOf(UnauthorizedException.class, this.resolvedExceptions.get(0));
    assertFalse(observed.chainInvoked());
    assertNull(SecurityContextHolder.getContext().getAuthentication());
  }

  @Test
  void accessTokenAuthenticatesAndBindsTheTenantOnlyForTheRequest() throws Exception {
    final String accessToken = this.tokenService.generateAccessToken(
        "user-1", TENANT_ID, Set.of("ROLE_USER"), PrincipalType.TENANT_USER);

    final Observed observed = performRequest(accessToken);

    assertTrue(this.resolvedExceptions.isEmpty());
    assertTrue(observed.chainInvoked());
    assertEquals("user-1", observed.authentication().getPrincipal());
    assertEquals(TENANT_ID, observed.tenantId());
    assertFalse(TenantContext.isSet(), "the tenant binding must not outlive the request");
  }

  @Test
  void platformAccessTokenAuthenticatesWithoutBindingATenant() throws Exception {
    final String accessToken = this.tokenService.generateAccessToken(
        "platform-1", "platform_tenant", Set.of("ROLE_PLATFORM_ADMIN"), PrincipalType.PLATFORM_USER);

    final Observed observed = performRequest(accessToken);

    assertTrue(observed.chainInvoked());
    assertEquals("platform-1", observed.authentication().getPrincipal());
    assertNull(observed.tenantId());
  }

  @Test
  void tenantTokenWithoutTenantClaimIsRejected() throws Exception {
    final String token = Jwts.builder()
        .id("jti-1")
        .subject("user-1")
        .issuer("lirmo-saas-app")
        .audience().add("multitenate-tenant-api").and()
        .claim("roles", "ROLE_USER")
        .claim("principal_type", "TENANT_USER")
        .claim("token_use", "access")
        .issuedAt(new Date())
        .expiration(new Date(System.currentTimeMillis() + 300_000))
        .signWith(KEYS.getPrivate(), Jwts.SIG.RS512)
        .compact();

    final Observed observed = performRequest(token);

    assertEquals(1, this.resolvedExceptions.size());
    assertInstanceOf(UnauthorizedException.class, this.resolvedExceptions.get(0));
    assertFalse(observed.chainInvoked());
  }

  @Test
  void malformedBearerTokenIsRejected() throws Exception {
    final Observed observed = performRequest("not-a-jwt");

    assertEquals(1, this.resolvedExceptions.size());
    assertInstanceOf(UnauthorizedException.class, this.resolvedExceptions.get(0));
    assertFalse(observed.chainInvoked());
  }

  @Test
  void requestWithoutAuthorizationHeaderContinuesUnauthenticated() throws Exception {
    final Observed observed = performRequest(null);

    assertTrue(this.resolvedExceptions.isEmpty());
    assertTrue(observed.chainInvoked());
    assertNull(observed.authentication());
  }

  private Observed performRequest(final String bearerTokenOrNull) throws ServletException, IOException {
    final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/products");
    if (bearerTokenOrNull != null) {
      request.addHeader("Authorization", "Bearer " + bearerTokenOrNull);
    }
    final AtomicReference<Observed> observed = new AtomicReference<>(new Observed(false, null, null));
    final FilterChain chain = (req, res) -> observed.set(new Observed(
        true, SecurityContextHolder.getContext().getAuthentication(), TenantContext.getCurrentTenant()));

    this.filter.doFilter(request, new MockHttpServletResponse(), chain);
    return observed.get();
  }

  /**
   * What the downstream chain saw; the filter clears its tenant binding as soon as the chain returns.
   */
  private record Observed(boolean chainInvoked, Authentication authentication,
                          String tenantId) {
  }
}
