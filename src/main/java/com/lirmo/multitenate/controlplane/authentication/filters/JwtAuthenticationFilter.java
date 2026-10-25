package com.lirmo.multitenate.controlplane.authentication.filters;

import com.lirmo.multitenate.configuration.tenantConfig.TenantContext;
import com.lirmo.multitenate.controlplane.authentication.constants.SecurityEndpoints;
import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;
import com.lirmo.multitenate.controlplane.authentication.domain.port.in.TokenService;
import com.lirmo.multitenate.shared.exception.UnauthorizedException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatchers;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class JwtAuthenticationFilter extends OncePerRequestFilter {

  private static final RequestMatcher PUBLIC_ENDPOINTS_MATCHER = RequestMatchers.anyOf(
      Arrays.stream(SecurityEndpoints.PUBLIC_URLS)
          .map(PathPatternRequestMatcher::pathPattern)
          .toArray(RequestMatcher[]::new)
  );
  private final TokenService tokenService;
  private final HandlerExceptionResolver handlerExceptionResolver;

  @Override
  protected boolean shouldNotFilter(final HttpServletRequest request) {
    return PUBLIC_ENDPOINTS_MATCHER.matches(request);
  }

  @Override
  protected void doFilterInternal(final HttpServletRequest request,
                                  final HttpServletResponse response,
                                  final FilterChain filterChain)
      throws ServletException, IOException {
    try {
      final Optional<String> jwt = extractBearerToken(request);
      jwt.ifPresent(token -> authenticate(token, request));
      filterChain.doFilter(request, response);
    } catch (final Exception ex) {
      this.handlerExceptionResolver.resolveException(request, response, null, ex);
    } finally {
      TenantContext.clear();
    }
  }

  private void authenticate(final String token, final HttpServletRequest request) {
    final TokenClaims claims = this.tokenService.parseAccessToken(token);

    if (claims.principalType() == TokenClaims.PrincipalType.TENANT_USER) {
      if (claims.tenantId() == null) {
        throw new UnauthorizedException("Tenant-user token missing required tenant claim");
      }
      TenantContext.setCurrentTenant(claims.tenantId());
    }
    final Set<SimpleGrantedAuthority> authorities = claims.roles().stream()
        .map(SimpleGrantedAuthority::new)
        .collect(Collectors.toSet());
    final UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
        claims.userId(), null, authorities);
    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
    SecurityContextHolder.getContext().setAuthentication(authentication);

    log.debug("User authenticated - userId: {}, tenant: {}, roles: {}",
        claims.userId(), claims.tenantId(), claims.roles());
  }

  private Optional<String> extractBearerToken(final HttpServletRequest request) {
    return Optional.ofNullable(request.getHeader("Authorization"))
        .filter(header -> header.startsWith("Bearer "))
        .map(header -> header.substring(7));
  }
}