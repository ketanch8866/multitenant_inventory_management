package com.lirmo.multitenate.testsupport;

import com.lirmo.multitenate.configuration.tenantConfig.TenantContext;
import com.lirmo.multitenate.controlplane.authentication.application.service.AuthenticationService;
import com.lirmo.multitenate.controlplane.authentication.application.service.CustomUserDetailsService;
import com.lirmo.multitenate.controlplane.authentication.application.service.PlatformAuthenticationService;
import com.lirmo.multitenate.controlplane.authentication.application.service.RefreshTokenService;
import com.lirmo.multitenate.controlplane.authentication.application.service.support.RefreshTokenCodec;
import com.lirmo.multitenate.controlplane.authentication.configuration.JwtProperties;
import com.lirmo.multitenate.controlplane.authentication.domain.models.ClientContext;
import com.lirmo.multitenate.controlplane.authentication.domain.port.out.AuthUserLookupPort;
import com.lirmo.multitenate.controlplane.authentication.domain.port.out.TenantLookupPort;
import com.lirmo.multitenate.controlplane.authentication.models.AuthenticatedUser;
import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformRole;
import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.controlplane.user.domain.model.UserRole;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Everything the two authentication services need, wired to in-memory fakes around the real RefreshTokenService:
 * one tenant ("acme"), users that tests add, change or remove, and a clock that tests move.
 */
public final class AuthWorld {

  public static final Instant START = Instant.parse("2026-10-24T10:00:00Z");
  public static final ClientContext CLIENT = new ClientContext("203.0.113.7", "JUnit");
  public static final String COMPANY_CODE = "acme";
  public static final String TENANT_ID = "tenant-1";
  public static final String PASSWORD = "correct-horse-battery";

  public final MutableClock clock = new MutableClock(START);
  public final InMemoryRefreshTokenStore store = new InMemoryRefreshTokenStore();
  public final FakeTokenService tokens = new FakeTokenService();
  public final RefreshTokenCodec codec = new RefreshTokenCodec();
  public final RefreshTokenService refreshTokens = new RefreshTokenService(
      this.store, this.codec, new SequentialIdGenerator(), jwtProperties(), this.clock);

  private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
  private final Map<String, AuthenticatedUser> tenantUsers = new LinkedHashMap<>();
  private final InMemoryPlatformUsers platformUsers = new InMemoryPlatformUsers();
  private boolean tenantActive = true;

  private static JwtProperties jwtProperties() {
    return JwtProperties.builder()
        .privateKeyPem("not-used")
        .publicKeyPem("not-used")
        .accessTokenExpiration(Duration.ofMinutes(15))
        .refreshTokenExpiration(Duration.ofDays(30))
        .build();
  }

  /**
   * Adds, or replaces, the tenant user with this id; every user's password is {@link #PASSWORD}.
   */
  public AuthenticatedUser tenantUser(final String id, final String username, final boolean enabled) {
    final AuthenticatedUser user = new AuthenticatedUser(
        id, TENANT_ID, username, this.passwordEncoder.encode(PASSWORD), Set.of(UserRole.ROLE_USER),
        username + " Example", enabled);
    this.tenantUsers.put(id, user);
    return user;
  }

  public void removeTenantUser(final String id) {
    this.tenantUsers.remove(id);
  }

  public PlatformUser platformUser(final String id, final String username) {
    final PlatformUser user = PlatformUser.builder()
        .id(id)
        .username(username)
        .email(username + "@example.test")
        .password(this.passwordEncoder.encode(PASSWORD))
        .roles(Set.of(PlatformRole.ROLE_PLATFORM_ADMIN))
        .firstName("Root")
        .lastName("Admin")
        .build();
    this.platformUsers.save(user);
    return user;
  }

  public void removePlatformUser(final String id) {
    this.platformUsers.remove(id);
  }

  /**
   * From now on the tenant counts as suspended: no logins, and refresh tokens stop working.
   */
  public void deactivateTenant() {
    this.tenantActive = false;
  }

  public AuthenticationService tenantService() {
    final Map<String, AuthenticatedUser> users = this.tenantUsers;
    final AuthUserLookupPort lookup = new AuthUserLookupPort() {
      @Override
      public Optional<AuthenticatedUser> findByUsername(final String tenantId, final String username) {
        return users.values().stream()
            .filter(user -> user.tenantId().equals(tenantId) && user.username().equals(username))
            .findFirst();
      }

      @Override
      public Optional<AuthenticatedUser> findById(final String tenantId, final String userId) {
        return Optional.ofNullable(users.get(userId)).filter(user -> user.tenantId().equals(tenantId));
      }
    };
    // like the real provider chain, the tenant comes from the thread-bound TenantContext, not from the request
    final AuthenticationManager manager = authentication -> {
      final AuthenticatedUser user = lookup
          .findByUsername(TenantContext.getCurrentTenant(), String.valueOf(authentication.getPrincipal()))
          .orElseThrow(() -> new BadCredentialsException("bad credentials"));
      if (!this.passwordEncoder.matches(String.valueOf(authentication.getCredentials()), user.password())) {
        throw new BadCredentialsException("bad credentials");
      }
      return new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
    };
    final TenantLookupPort tenantLookup = new TenantLookupPort() {
      @Override
      public Optional<String> resolveActiveTenantId(final String companyCode) {
        return COMPANY_CODE.equals(companyCode) && AuthWorld.this.tenantActive
            ? Optional.of(TENANT_ID) : Optional.empty();
      }

      @Override
      public boolean isActive(final String tenantId) {
        return TENANT_ID.equals(tenantId) && AuthWorld.this.tenantActive;
      }
    };
    return new AuthenticationService(
        manager,
        this.tokens,
        new CustomUserDetailsService(lookup),
        tenantLookup,
        this.refreshTokens);
  }

  public PlatformAuthenticationService platformService() {
    return new PlatformAuthenticationService(
        this.platformUsers, this.passwordEncoder, this.tokens, this.refreshTokens);
  }
}
