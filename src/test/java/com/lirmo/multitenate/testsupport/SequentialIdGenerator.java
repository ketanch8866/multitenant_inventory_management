package com.lirmo.multitenate.testsupport;

import com.lirmo.multitenate.shared.id.IdGenerator;

import java.util.UUID;

/** Predictable ids: 0...01, 0...02, and so on. */
public final class SequentialIdGenerator implements IdGenerator {

  private long next;

  @Override
  public UUID newId() {
    this.next++;
    return new UUID(0L, this.next);
  }
}
