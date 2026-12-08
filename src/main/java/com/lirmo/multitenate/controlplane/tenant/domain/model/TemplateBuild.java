package com.lirmo.multitenate.controlplane.tenant.domain.model;

/**
 * What asking for a template of one schema version on one shard did.
 */
public enum TemplateBuild {
  /** This call built it. */
  BUILT,
  /** A finished one of that version was already there, so nothing was built. */
  ALREADY_READY,
  /** Another instance is building it right now, so this one left it alone. */
  BUSY
}
