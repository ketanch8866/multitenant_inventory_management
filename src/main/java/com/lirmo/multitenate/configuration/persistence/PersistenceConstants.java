package com.lirmo.multitenate.configuration.persistence;


public final class PersistenceConstants {

  private PersistenceConstants() {
  }

  public static final String MASTER_PERSISTENCE_UNIT = "master";
  public static final String TENANT_PERSISTENCE_UNIT = "tenant";

  public static final String CONTROL_PLANE_PACKAGE =
      "com.lirmo.multitenate.controlplane";

  public static final String DATA_PLANE_PACKAGE =
      "com.lirmo.multitenate.dataplane";
}