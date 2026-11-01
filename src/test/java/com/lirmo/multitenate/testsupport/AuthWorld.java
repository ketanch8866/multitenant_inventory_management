package com.lirmo.multitenate.testsupport;

import com.lirmo.multitenate.controlplane.authentication.application.service.AuthenticationService;
import com.lirmo.multitenate.controlplane.authentication.application.service.CustomUserDetailsService;
import com.lirmo.multitenate.controlplane.authentication.application.service.PlatformAuthenticationService;
import com.lirmo.multitenate.controlplane.authentication.application.service.RefreshTokenService;
import com.lirmo.multitenate.controlplane.authentication.application.service.support.RefreshTokenCodec;
import com.lirmo.multitenate.configuration.tenantConfig.TenantContext;
import com.lirmo.multitenate.controlplane.authentication.configuration.JwtProperties;
import com.lirmo.multitenate.controlplane.authentication.domain.models.ClientContext;
import com.lirmo.multitenate.controlplane.authentication.domain.port.out.AuthUserLookupPort;
import com.lirmo.multitenate.controlplane.authentication.models.AuthenticatedUser;
import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformRole;
import com.lirmo.multitenate.controlplane.platformuser.domain.model.PlatformUser;
import com.lirmo.multitenate.controlplane.platformuser.domain.port.out.PlatformUserRepository;
import com.lirmo.multitenate.controlplane.user.domain.model.UserRole;
import com.lirmo.multitenate.shared.models.PageResult;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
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
  private final Map<String, PlatformUser> platformUsers = new LinkedHashMap<>();

  /** Adds, or replaces, the tenant user with this id; every user's password is {@link #PASSWORD}. */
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
    this.platformUsers.put(id, user);
    return user;
  }

  public void removePlatformUser(final String id) {
    this.platformUsers.remove(id);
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
    return new AuthenticationService(
        manager,
        this.tokens,
        new CustomUserDetailsService(lookup),
        companyCode -> COMPANY_CODE.equals(companyCode) ? Optional.of(TENANT_ID) : Optional.empty(),
        this.refreshTokens);
  }

  public PlatformAuthenticationService platformService() {
    return new PlatformAuthenticationService(
        new PlatformUsers(this.platformUsers), this.passwordEncoder, this.tokens, this.refreshTokens);
  }

  private static JwtProperties jwtProperties() {
    return JwtProperties.builder()
        .privateKeyPem("not-used")
        .publicKeyPem("not-used")
        .accessTokenExpiration(Duration.ofMinutes(15))
        .refreshTokenExpiration(Duration.ofDays(30))
        .build();
  }

  /** Only lookups by username and id are expected; any other call is a bug in the code under test. */
  private record PlatformUsers(Map<String, PlatformUser> byId) implements PlatformUserRepository {

    @Override
    public Optional<PlatformUser> findByUsernameAndDeletedFalse(final String username) {
      return this.byId.values().stream().filter(user -> user.getUsername().equals(username)).findFirst();
    }

    @Override
    public Optional<PlatformUser> findByIdAndDeletedFalse(final String id) {
      return Optional.ofNullable(this.byId.get(id));
    }

    @Override
    public PageResult<PlatformUser> findAll(final int page, final int size) {
      return new PageResult<>(List.copyOf(this.byId.values()), page, size, this.byId.size(), 1);
    }

    @Override
    public boolean existsByUsernameAndDeletedFalse(final String username) {
      throw new UnsupportedOperationException();
    }

    @Override
    public boolean existsByEmailAndDeletedFalse(final String email) {
      throw new UnsupportedOperationException();
    }

    @Override
    public PlatformUser save(final PlatformUser user) {
      throw new UnsupportedOperationException();
    }
  }
}
