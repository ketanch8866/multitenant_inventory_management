package com.lirmo.multitenate.testsupport;

import com.lirmo.multitenate.shared.id.IdGenerator;

import java.util.UUID;

/** Ids that count up, so a test knows what name a tenant's database will get. */
public final class SequentialIds implements IdGenerator {

  private long last;

  @Override
  public UUID newId() {
    this.last++;
    return new UUID(0x0000000000007000L, 0x8000000000000000L + this.last);
  }
}
