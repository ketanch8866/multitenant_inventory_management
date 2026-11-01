package com.lirmo.multitenate.testsupport;

import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRecord;
import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims;
import com.lirmo.multitenate.controlplane.authentication.domain.port.out.RefreshTokenStore;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The store's contract in memory; the SQL behind the real one is covered by JdbcRefreshTokenStoreIT. */
public final class InMemoryRefreshTokenStore implements RefreshTokenStore {

  private final Map<String, RefreshTokenRecord> byHash = new LinkedHashMap<>();

  @Override
  public void insert(final RefreshTokenRecord token) {
    if (this.byHash.putIfAbsent(token.tokenHash(), token) != null) {
      throw new IllegalStateException("duplicate token hash");
    }
  }

  @Override
  public Optional<RefreshTokenRecord> consumeActive(final String tokenHash,
                                                    final TokenClaims.PrincipalType principalType,
                                                    final Instant now) {
    final RefreshTokenRecord token = this.byHash.get(tokenHash);
    if (token == null
        || token.principal().type() != principalType
        || token.isRotated()
        || token.isRevoked()
        || token.isExpiredAt(now)) {
      return Optional.empty();
    }
    final RefreshTokenRecord rotated = copyOf(token, now, token.revokedAt());
    this.byHash.put(tokenHash, rotated);
    return Optional.of(rotated);
  }

  @Override
  public Optional<RefreshTokenRecord> findByHash(final String tokenHash) {
    return Optional.ofNullable(this.byHash.get(tokenHash));
  }

  @Override
  public int revokeFamily(final UUID familyId, final Instant now) {
    int revoked = 0;
    for (final Map.Entry<String, RefreshTokenRecord> entry : this.byHash.entrySet()) {
      final RefreshTokenRecord token = entry.getValue();
      if (token.familyId().equals(familyId) && !token.isRevoked()) {
        entry.setValue(copyOf(token, token.rotatedAt(), now));
        revoked++;
      }
    }
    return revoked;
  }

  public int size() {
    return this.byHash.size();
  }

  public List<RefreshTokenRecord> all() {
    return new ArrayList<>(this.byHash.values());
  }

  public RefreshTokenRecord only() {
    assertEquals(1, this.byHash.size());
    return this.byHash.values().iterator().next();
  }

  private static RefreshTokenRecord copyOf(final RefreshTokenRecord token, final Instant rotatedAt,
                                           final Instant revokedAt) {
    return new RefreshTokenRecord(token.id(), token.familyId(), token.tokenHash(), token.principal(),
        token.issuedAt(), token.expiresAt(), rotatedAt, revokedAt, token.client());
  }
}
