package com.lirmo.multitenate.controlplane.authentication.application.service;

import com.lirmo.multitenate.controlplane.authentication.application.service.support.RefreshTokenCodec;
import com.lirmo.multitenate.controlplane.authentication.configuration.JwtProperties;
import com.lirmo.multitenate.controlplane.authentication.domain.models.*;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRotation.Reason;
import com.lirmo.multitenate.controlplane.authentication.domain.port.in.RefreshTokenUseCase;
import com.lirmo.multitenate.controlplane.authentication.domain.port.out.RefreshTokenStore;
import com.lirmo.multitenate.shared.id.IdGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class RefreshTokenService implements RefreshTokenUseCase {

  private final RefreshTokenStore store;
  private final RefreshTokenCodec codec;
  private final IdGenerator ids;
  private final JwtProperties jwtProperties;
  private final Clock clock;

  private static RefreshTokenRotation rejected(final Reason reason) {
    return new RefreshTokenRotation.Rejected(reason);
  }

  @Override
  @Transactional(transactionManager = "masterTransactionManager")
  public String issue(final RefreshPrincipal principal, final ClientContext client) {
    final Instant now = this.clock.instant();
    final String rawToken = this.codec.newToken();
    this.store.insert(RefreshTokenRecord.issued(
        this.ids.newId(), this.ids.newId(), this.codec.hash(rawToken), principal,
        now, now.plus(this.jwtProperties.refreshTokenExpiration()), client));
    return rawToken;
  }

  /**
   * Consuming the presented token and inserting its successor share one transaction. A refusal is returned rather
   * than thrown on purpose: reuse detection revokes the family, and an exception here would roll that revocation back.
   */
  @Override
  @Transactional(transactionManager = "masterTransactionManager")
  public RefreshTokenRotation rotate(final String rawToken, final TokenClaims.PrincipalType expectedType,
                                     final ClientContext client) {
    if (!this.codec.isWellFormed(rawToken)) {
      return rejected(Reason.UNKNOWN);
    }
    final Instant now = this.clock.instant();
    final String hash = this.codec.hash(rawToken);
    return this.store.consumeActive(hash, expectedType, now)
        .<RefreshTokenRotation>map(consumed -> successorOf(consumed, now, client))
        .orElseGet(() -> refusalFor(hash, expectedType, now));
  }

  @Override
  @Transactional(transactionManager = "masterTransactionManager")
  public void revokeFamily(final UUID familyId) {
    final int revoked = this.store.revokeFamily(familyId, this.clock.instant());
    log.info("Refresh token family {} revoked ({} tokens)", familyId, revoked);
  }

  /**
   * Silent for anything it does not recognise, so it cannot be used to find out which tokens exist. A token that was
   * already exchanged still ends its session: holding one proves the caller belongs to it.
   */
  @Override
  @Transactional(transactionManager = "masterTransactionManager")
  public void logout(final String rawToken, final TokenClaims.PrincipalType expectedType) {
    if (!this.codec.isWellFormed(rawToken)) {
      return;
    }
    this.store.findByHash(this.codec.hash(rawToken))
        .filter(token -> token.principal().type() == expectedType)
        .ifPresent(token -> revokeFamily(token.familyId()));
  }

  @Override
  @Transactional(transactionManager = "masterTransactionManager")
  public void revokeSessionsOf(final TokenClaims.PrincipalType principalType, final String principalId) {
    final int revoked = this.store.revokeAllOf(principalType, principalId, this.clock.instant());
    log.info("Revoked {} refresh tokens of a {}", revoked, principalType);
  }

  @Override
  @Transactional(transactionManager = "masterTransactionManager")
  public void revokeSessionsOfTenant(final String tenantId) {
    final int revoked = this.store.revokeAllOfTenant(tenantId, this.clock.instant());
    log.info("Revoked {} refresh tokens of tenant {}", revoked, tenantId);
  }

  private RefreshTokenRotation successorOf(final RefreshTokenRecord consumed, final Instant now,
                                           final ClientContext client) {
    final String newRawToken = this.codec.newToken();
    this.store.insert(RefreshTokenRecord.issued(
        this.ids.newId(), consumed.familyId(), this.codec.hash(newRawToken), consumed.principal(),
        now, consumed.expiresAt(), client));
    return new RefreshTokenRotation.Rotated(newRawToken, consumed.principal(), consumed.familyId());
  }

  private RefreshTokenRotation refusalFor(final String hash, final TokenClaims.PrincipalType expectedType,
                                          final Instant now) {
    final Optional<RefreshTokenRecord> found = this.store.findByHash(hash);
    // A token of the other principal type is none of this caller's business. Acting on it would let the tenant
    // endpoint end platform sessions, or the other way round.
    if (found.isEmpty() || found.get().principal().type() != expectedType) {
      return rejected(Reason.UNKNOWN);
    }
    final RefreshTokenRecord token = found.get();
    if (token.isRevoked()) {
      return rejected(Reason.REVOKED);
    }
    if (token.isRotated()) {
      final int revoked = this.store.revokeFamily(token.familyId(), now);
      log.warn("Refresh token reuse detected - family {} revoked ({} tokens)", token.familyId(), revoked);
      return rejected(Reason.REUSE_DETECTED);
    }
    if (token.isExpiredAt(now)) {
      return rejected(Reason.EXPIRED);
    }
    return rejected(Reason.UNKNOWN);
  }
}
