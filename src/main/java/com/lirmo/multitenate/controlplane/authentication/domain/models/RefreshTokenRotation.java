package com.lirmo.multitenate.controlplane.authentication.domain.models;

import java.util.UUID;

/**
 * Outcome of presenting a refresh token. A bad token is a normal outcome here, not an exception.
 */
public sealed interface RefreshTokenRotation {

  enum Reason {
    UNKNOWN,
    EXPIRED,
    REVOKED,
    /**
     * An already-exchanged token was presented again, so the whole family has just been revoked.
     */
    REUSE_DETECTED
  }

  /**
   * The token was valid: it has been consumed and replaced by {@code newRawToken}.
   */
  record Rotated(String newRawToken, RefreshPrincipal principal,
                 UUID familyId) implements RefreshTokenRotation {
  }

  /**
   * The token was refused and nothing was issued.
   */
  record Rejected(Reason reason) implements RefreshTokenRotation {
  }
}