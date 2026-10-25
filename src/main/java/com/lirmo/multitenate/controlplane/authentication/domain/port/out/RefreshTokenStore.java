package com.lirmo.multitenate.controlplane.authentication.domain.port.out;

import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRecord;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenStore {

  void insert(RefreshTokenRecord token);

  /**
   * Marks the token as exchanged if, and only if, it is still usable at {@code now}: not rotated, not revoked, not
   * expired. When several callers race for the same token exactly one gets the record back.
   */
  Optional<RefreshTokenRecord> consumeActive(String tokenHash, Instant now);

  Optional<RefreshTokenRecord> findByHash(String tokenHash);

  /**
   * Revokes every not-yet-revoked token of the family and returns how many that was.
   */
  int revokeFamily(UUID familyId, Instant now);
}