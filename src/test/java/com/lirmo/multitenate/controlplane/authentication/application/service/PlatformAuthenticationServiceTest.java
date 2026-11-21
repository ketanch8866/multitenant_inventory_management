package com.lirmo.multitenate.controlplane.authentication.application.service;

import com.lirmo.multitenate.configuration.tenantConfig.TenantContext;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshPrincipal;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRecord;
import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;
import com.lirmo.multitenate.controlplane.authentication.web.dto.*;
import com.lirmo.multitenate.shared.exception.UnauthorizedException;
import com.lirmo.multitenate.testsupport.AuthWorld;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.lirmo.multitenate.testsupport.AuthWorld.*;
import static org.junit.jupiter.api.Assertions.*;

class PlatformAuthenticationServiceTest {

  private final AuthWorld world = new AuthWorld();
  private final PlatformAuthenticationService service = this.world.platformService();

  @BeforeEach
  void rootExists() {
    this.world.platformUser("root-1", "root");
  }

  @AfterEach
  void clearTenantContext() {
    TenantContext.clear();
  }

  @Test
  void loginIssuesAnAccessTokenAndAnOpaqueRefreshToken() {
    final PlatformLoginResponse response = login();

    final TokenClaims access = this.world.tokens.parseAccessToken(response.accessToken());
    assertEquals("root-1", access.userId());
    assertEquals(TokenClaims.PrincipalType.PLATFORM_USER, access.principalType());
    assertTrue(access.roles().contains("ROLE_PLATFORM_ADMIN"));
    assertTrue(this.world.codec.isWellFormed(response.refreshToken()));
    final RefreshTokenRecord stored = this.world.store.only();
    assertEquals(this.world.codec.hash(response.refreshToken()), stored.tokenHash());
    assertEquals(new RefreshPrincipal.OfPlatformUser("root-1"), stored.principal());
    assertEquals(CLIENT, stored.client());
  }

  @Test
  void loginWithAWrongPasswordIssuesNothing() {
    assertThrows(UnauthorizedException.class,
        () -> this.service.login(new PlatformLoginRequest("root", "wrong"), CLIENT));

    assertEquals(0, this.world.store.size());
  }

  @Test
  void loginForAnUnknownUserIssuesNothing() {
    assertThrows(UnauthorizedException.class,
        () -> this.service.login(new PlatformLoginRequest("nobody", PASSWORD), CLIENT));

    assertEquals(0, this.world.store.size());
  }

  @Test
  void refreshExchangesTheTokenForANewPair() {
    final PlatformLoginResponse first = login();

    final PlatformLoginResponse second = this.service.refresh(new RefreshTokenRequest(first.refreshToken()), CLIENT);

    assertNotEquals(first.refreshToken(), second.refreshToken());
    assertEquals("root-1", this.world.tokens.parseAccessToken(second.accessToken()).userId());
    assertEquals(2, this.world.store.size());
  }

  @Test
  void aReplayedRefreshTokenIsRefusedAndEndsTheSession() {
    final PlatformLoginResponse first = login();
    final PlatformLoginResponse second = this.service.refresh(new RefreshTokenRequest(first.refreshToken()), CLIENT);

    assertThrows(UnauthorizedException.class,
        () -> this.service.refresh(new RefreshTokenRequest(first.refreshToken()), CLIENT));

    assertThrows(UnauthorizedException.class,
        () -> this.service.refresh(new RefreshTokenRequest(second.refreshToken()), CLIENT));
  }

  @Test
  void aTenantRefreshTokenIsRefusedHereWithoutBeingConsumed() {
    this.world.tenantUser("user-1", "alice", true);
    final LoginResponse tenantLogin =
        this.world.tenantService().login(new LoginRequest(COMPANY_CODE, "alice", PASSWORD), CLIENT);

    assertThrows(UnauthorizedException.class,
        () -> this.service.refresh(new RefreshTokenRequest(tenantLogin.refreshToken()), CLIENT));

    final LoginResponse refreshed = this.world.tenantService()
        .refresh(new RefreshTokenRequest(tenantLogin.refreshToken()), CLIENT);
    assertEquals("user-1", refreshed.user().id());
  }

  @Test
  void refreshEndsTheSessionWhenThePlatformUserWasDeleted() {
    final PlatformLoginResponse login = login();
    this.world.removePlatformUser("root-1");

    assertThrows(UnauthorizedException.class,
        () -> this.service.refresh(new RefreshTokenRequest(login.refreshToken()), CLIENT));

    assertTrue(this.world.store.all().stream().allMatch(RefreshTokenRecord::isRevoked),
        "the successor issued during the refused refresh must not survive");
  }

  @Test
  void logoutEndsTheSession() {
    final PlatformLoginResponse login = login();

    this.service.logout(new RefreshTokenRequest(login.refreshToken()));

    assertThrows(UnauthorizedException.class,
        () -> this.service.refresh(new RefreshTokenRequest(login.refreshToken()), CLIENT));
  }

  @Test
  void logoutEverywhereEndsEveryLoginOfThatPlatformUser() {
    final PlatformLoginResponse firstLogin = login();
    final PlatformLoginResponse secondLogin = login();

    this.service.logoutEverywhere("root-1");

    assertThrows(UnauthorizedException.class,
        () -> this.service.refresh(new RefreshTokenRequest(firstLogin.refreshToken()), CLIENT));
    assertThrows(UnauthorizedException.class,
        () -> this.service.refresh(new RefreshTokenRequest(secondLogin.refreshToken()), CLIENT));
  }

  private PlatformLoginResponse login() {
    return this.service.login(new PlatformLoginRequest("root", PASSWORD), CLIENT);
  }
}
