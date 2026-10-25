package com.lirmo.multitenate.shared.id;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.UUID;

/**
 * UUIDv7 (RFC 9562): a 48-bit Unix-millisecond timestamp followed by random bits. Ids created later sort later, so
 * inserts into a primary-key index stay near its right edge instead of scattering like random UUIDs do.
 */
@Component
public class UuidV7Generator implements IdGenerator {

  private static final long VERSION_7 = 0x7000L;
  private static final long VARIANT_MASK = 0x3FFF_FFFF_FFFF_FFFFL;
  private static final long VARIANT_RFC_9562 = 0x8000_0000_0000_0000L;
  private static final int RANDOM_A_BOUND = 1 << 12;

  private final Clock clock;
  private final SecureRandom random = new SecureRandom();

  public UuidV7Generator(final Clock clock) {
    this.clock = clock;
  }

  @Override
  public UUID newId() {
    final long mostSignificant = (this.clock.millis() << 16) | VERSION_7 | this.random.nextInt(RANDOM_A_BOUND);
    final long leastSignificant = (this.random.nextLong() & VARIANT_MASK) | VARIANT_RFC_9562;
    return new UUID(mostSignificant, leastSignificant);
  }
}
