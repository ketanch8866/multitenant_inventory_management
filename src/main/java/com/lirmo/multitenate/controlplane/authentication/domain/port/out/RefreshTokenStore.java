package com.lirmo.multitenate.controlplane.authentication.domain.port.out;

import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRecord;
import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenStore {

  void insert(RefreshTokenRecord token);

  /**
   * Marks the token as exchanged if, and only if, it belongs to a principal of the given type and is still usable at
   * {@code now}: not rotated, not revoked, not expired. When several callers race for the same token exactly one gets
   * the record back.
   */
  Optional<RefreshTokenRecord> consumeActive(String tokenHash, TokenClaims.PrincipalType principalType, Instant now);

  Optional<RefreshTokenRecord> findByHash(String tokenHash);

  /**
   * Revokes every not-yet-revoked token of the family and returns how many that was.
   */
  int revokeFamily(UUID familyId, Instant now);

  /**
   * Revokes every live token of one principal, whichever family it belongs to, and returns how many that was.
   */
  int revokeAllOf(TokenClaims.PrincipalType principalType, String principalId, Instant now);

  /**
   * Revokes every live token of every user of one tenant and returns how many that was.
   */
  int revokeAllOfTenant(String tenantId, Instant now);
}
