package com.lirmo.multitenate.controlplane.authentication.application.service;

import com.lirmo.multitenate.controlplane.authentication.application.service.support.RefreshTokenCodec;
import com.lirmo.multitenate.controlplane.authentication.configuration.JwtProperties;
import com.lirmo.multitenate.controlplane.authentication.domain.models.ClientContext;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshPrincipal;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRecord;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRotation;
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

@Service
@RequiredArgsConstructor
@Slf4j
public class RefreshTokenService implements RefreshTokenUseCase {

  private final RefreshTokenStore store;
  private final RefreshTokenCodec codec;
  private final IdGenerator ids;
  private final JwtProperties jwtProperties;
  private final Clock clock;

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
  public RefreshTokenRotation rotate(final String rawToken, final ClientContext client) {
    if (!this.codec.isWellFormed(rawToken)) {
      return new RefreshTokenRotation.Rejected(Reason.UNKNOWN);
    }
    final Instant now = this.clock.instant();
    final String hash = this.codec.hash(rawToken);
    return this.store.consumeActive(hash, now)
        .<RefreshTokenRotation>map(consumed -> successorOf(consumed, now, client))
        .orElseGet(() -> refusalFor(hash, now));
  }

  private RefreshTokenRotation successorOf(final RefreshTokenRecord consumed, final Instant now,
                                           final ClientContext client) {
    final String newRawToken = this.codec.newToken();
    this.store.insert(RefreshTokenRecord.issued(
        this.ids.newId(), consumed.familyId(), this.codec.hash(newRawToken), consumed.principal(),
        now, consumed.expiresAt(), client));
    return new RefreshTokenRotation.Rotated(newRawToken, consumed.principal(), consumed.familyId());
  }

  private RefreshTokenRotation refusalFor(final String hash, final Instant now) {
    final Optional<RefreshTokenRecord> found = this.store.findByHash(hash);
    if (found.isEmpty()) {
      return new RefreshTokenRotation.Rejected(Reason.UNKNOWN);
    }
    final RefreshTokenRecord token = found.get();
    if (token.isRevoked()) {
      return new RefreshTokenRotation.Rejected(Reason.REVOKED);
    }
    if (token.isRotated()) {
      final int revoked = this.store.revokeFamily(token.familyId(), now);
      log.warn("Refresh token reuse detected - family {} revoked ({} tokens)", token.familyId(), revoked);
      return new RefreshTokenRotation.Rejected(Reason.REUSE_DETECTED);
    }
    if (token.isExpiredAt(now)) {
      return new RefreshTokenRotation.Rejected(Reason.EXPIRED);
    }
    return new RefreshTokenRotation.Rejected(Reason.UNKNOWN);
  }
}
