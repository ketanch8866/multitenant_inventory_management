package com.lirmo.multitenate.controlplane.authentication.filters;

import com.lirmo.multitenate.controlplane.authentication.infrastructure.ratelimit.InMemoryLoginRateLimiter;
import com.lirmo.multitenate.shared.response.ApiError;
import com.lirmo.multitenate.shared.response.ApiResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.Set;


@Component
@RequiredArgsConstructor
public class LoginRateLimitFilter extends OncePerRequestFilter {

  private static final Set<String> RATE_LIMITED_PATHS = Set.of(
      "/api/v1/auth/login",
      "/api/v1/platform/auth/login"
  );

  private final InMemoryLoginRateLimiter rateLimiter;
  private final ObjectMapper objectMapper;

  @Override
  protected void doFilterInternal(final HttpServletRequest request, final HttpServletResponse response,
                                  final FilterChain filterChain) throws ServletException, IOException {

    if (!isRateLimitedRequest(request)) {
      filterChain.doFilter(request, response);
      return;
    }

    final String clientIp = request.getRemoteAddr();
    final String key = clientIp + ":" + request.getRequestURI();

    if (!this.rateLimiter.tryAcquire(key)) {
      final long retryAfterSeconds = this.rateLimiter.secondsUntilWindowReset(key);
      response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
      writeTooManyRequests(response, request.getRequestURI());
      return;
    }

    filterChain.doFilter(request, response);
  }

  private boolean isRateLimitedRequest(final HttpServletRequest request) {
    return "POST".equalsIgnoreCase(request.getMethod()) && RATE_LIMITED_PATHS.contains(request.getRequestURI());
  }

  private void writeTooManyRequests(final HttpServletResponse response, final String path) throws IOException {
    response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    final ApiError error = ApiError.of(HttpStatus.TOO_MANY_REQUESTS,
        "Too many login attempts. Please try again shortly.", path, null);
    response.getWriter().write(this.objectMapper.writeValueAsString(ApiResponse.error(error)));
  }
}