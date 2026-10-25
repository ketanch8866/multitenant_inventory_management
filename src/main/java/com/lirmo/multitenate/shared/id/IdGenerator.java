package com.lirmo.multitenate.shared.id;

import java.util.UUID;

/** The only place identifiers are minted, so tests can control them and the scheme can change in one spot. */
public interface IdGenerator {

  UUID newId();
}
