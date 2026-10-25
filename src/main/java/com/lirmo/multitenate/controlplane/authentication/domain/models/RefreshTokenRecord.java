package com.lirmo.multitenate.controlplane.authentication.domain.models;


import java.time.Instant;
import java.util.UUID;

/**
 * One refresh token as stored; only the hash of the token is ever kept. {@code rotatedAt} is null until the token
 * has been exchanged for its successor, and {@code revokedAt} is null until its family has been revoked.
 */
public record RefreshTokenRecord(
    UUID id,
    UUID familyId,
    String tokenHash,
    RefreshPrincipal principal,
    Instant issuedAt,
    Instant expiresAt,
    Instant rotatedAt,
    Instant revokedAt,
    ClientContext client
) {

  public static RefreshTokenRecord issued(final UUID id, final UUID familyId, final String tokenHash,
                                          final RefreshPrincipal principal, final Instant issuedAt,
                                          final Instant expiresAt, final ClientContext client) {
    return new RefreshTokenRecord(id, familyId, tokenHash, principal, issuedAt, expiresAt, null, null, client);
  }

  public boolean isRotated() {
    return this.rotatedAt != null;
  }

  public boolean isRevoked() {
    return this.revokedAt != null;
  }

  public boolean isExpiredAt(final Instant instant) {
    return !this.expiresAt.isAfter(instant);
  }
}
