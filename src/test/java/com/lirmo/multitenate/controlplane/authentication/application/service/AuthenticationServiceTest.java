package com.lirmo.multitenate.controlplane.authentication.application.service;

import com.lirmo.multitenate.configuration.tenantConfig.TenantContext;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshPrincipal;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRecord;
import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;
import com.lirmo.multitenate.controlplane.authentication.web.dto.LoginRequest;
import com.lirmo.multitenate.controlplane.authentication.web.dto.LoginResponse;
import com.lirmo.multitenate.controlplane.authentication.web.dto.PlatformLoginRequest;
import com.lirmo.multitenate.controlplane.authentication.web.dto.PlatformLoginResponse;
import com.lirmo.multitenate.controlplane.authentication.web.dto.RefreshTokenRequest;
import com.lirmo.multitenate.shared.exception.UnauthorizedException;
import com.lirmo.multitenate.testsupport.AuthWorld;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static com.lirmo.multitenate.testsupport.AuthWorld.CLIENT;
import static com.lirmo.multitenate.testsupport.AuthWorld.COMPANY_CODE;
import static com.lirmo.multitenate.testsupport.AuthWorld.PASSWORD;
import static com.lirmo.multitenate.testsupport.AuthWorld.TENANT_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthenticationServiceTest {

  private final AuthWorld world = new AuthWorld();
  private final AuthenticationService service = this.world.tenantService();

  @BeforeEach
  void aliceExists() {
    this.world.tenantUser("user-1", "alice", true);
  }

  @AfterEach
  void clearTenantContext() {
    TenantContext.clear();
  }

  @Test
  void loginIssuesAnAccessTokenAndAnOpaqueRefreshToken() {
    final LoginResponse response = login();

    final TokenClaims access = this.world.tokens.parseAccessToken(response.accessToken());
    assertEquals("user-1", access.userId());
    assertEquals(TENANT_ID, access.tenantId());
    assertEquals(TokenClaims.PrincipalType.TENANT_USER, access.principalType());
    assertTrue(this.world.codec.isWellFormed(response.refreshToken()));
    assertEquals("alice", response.user().username());
    final RefreshTokenRecord stored = this.world.store.only();
    assertEquals(this.world.codec.hash(response.refreshToken()), stored.tokenHash());
    assertEquals(new RefreshPrincipal.OfTenantUser("user-1", TENANT_ID), stored.principal());
    assertEquals(CLIENT, stored.client());
    assertFalse(TenantContext.isSet(), "the tenant binding must not outlive the call");
  }

  @Test
  void loginWithAWrongPasswordIssuesNothing() {
    assertThrows(UnauthorizedException.class,
        () -> this.service.login(new LoginRequest(COMPANY_CODE, "alice", "wrong"), CLIENT));

    assertEquals(0, this.world.store.size());
  }

  @Test
  void loginForAnUnknownCompanyIssuesNothing() {
    assertThrows(UnauthorizedException.class,
        () -> this.service.login(new LoginRequest("nobody", "alice", PASSWORD), CLIENT));

    assertEquals(0, this.world.store.size());
  }

  @Test
  void refreshExchangesTheTokenForANewPair() {
    final LoginResponse first = login();
    this.world.clock.advance(Duration.ofMinutes(10));

    final LoginResponse second = this.service.refresh(new RefreshTokenRequest(first.refreshToken()), CLIENT);

    assertNotEquals(first.refreshToken(), second.refreshToken());
    assertNotEquals(first.accessToken(), second.accessToken());
    assertEquals("user-1", this.world.tokens.parseAccessToken(second.accessToken()).userId());
    assertEquals(2, this.world.store.size());
    final LoginResponse third = this.service.refresh(new RefreshTokenRequest(second.refreshToken()), CLIENT);
    assertEquals("user-1", third.user().id());
  }

  @Test
  void aReplayedRefreshTokenIsRefusedAndEndsTheSession() {
    final LoginResponse first = login();
    final LoginResponse second = this.service.refresh(new RefreshTokenRequest(first.refreshToken()), CLIENT);

    assertThrows(UnauthorizedException.class,
        () -> this.service.refresh(new RefreshTokenRequest(first.refreshToken()), CLIENT));

    assertThrows(UnauthorizedException.class,
        () -> this.service.refresh(new RefreshTokenRequest(second.refreshToken()), CLIENT));
  }

  @Test
  void accessTokensAndUnknownTokensAreRefusedWithoutSideEffects() {
    final LoginResponse login = login();
    final int before = this.world.store.size();

    assertThrows(UnauthorizedException.class,
        () -> this.service.refresh(new RefreshTokenRequest(login.accessToken()), CLIENT));
    assertThrows(UnauthorizedException.class,
        () -> this.service.refresh(new RefreshTokenRequest(this.world.codec.newToken()), CLIENT));

    assertEquals(before, this.world.store.size());
    assertEquals("user-1", this.service.refresh(new RefreshTokenRequest(login.refreshToken()), CLIENT).user().id());
  }

  @Test
  void aPlatformRefreshTokenIsRefusedHereWithoutBeingConsumed() {
    this.world.platformUser("root-1", "root");
    final PlatformLoginResponse platformLogin =
        this.world.platformService().login(new PlatformLoginRequest("root", PASSWORD), CLIENT);

    assertThrows(UnauthorizedException.class,
        () -> this.service.refresh(new RefreshTokenRequest(platformLogin.refreshToken()), CLIENT));

    final PlatformLoginResponse refreshed = this.world.platformService()
        .refresh(new RefreshTokenRequest(platformLogin.refreshToken()), CLIENT);
    assertEquals("root-1", refreshed.user().id());
  }

  @Test
  void refreshEndsTheSessionWhenTheAccountWasDisabledMeanwhile() {
    final LoginResponse login = login();
    this.world.tenantUser("user-1", "alice", false);

    assertThrows(UnauthorizedException.class,
        () -> this.service.refresh(new RefreshTokenRequest(login.refreshToken()), CLIENT));

    assertTrue(this.world.store.all().stream().allMatch(RefreshTokenRecord::isRevoked),
        "the successor issued during the refused refresh must not survive");
  }

  @Test
  void refreshEndsTheSessionWhenTheUserNoLongerExists() {
    final LoginResponse login = login();
    this.world.removeTenantUser("user-1");

    assertThrows(UnauthorizedException.class,
        () -> this.service.refresh(new RefreshTokenRequest(login.refreshToken()), CLIENT));

    assertTrue(this.world.store.all().stream().allMatch(RefreshTokenRecord::isRevoked));
  }

  @Test
  void refreshIsRefusedOnceTheSessionLifetimeIsOver() {
    final LoginResponse login = login();
    this.world.clock.advance(Duration.ofDays(31));

    assertThrows(UnauthorizedException.class,
        () -> this.service.refresh(new RefreshTokenRequest(login.refreshToken()), CLIENT));
  }

  private LoginResponse login() {
    return this.service.login(new LoginRequest(COMPANY_CODE, "alice", PASSWORD), CLIENT);
  }
}
