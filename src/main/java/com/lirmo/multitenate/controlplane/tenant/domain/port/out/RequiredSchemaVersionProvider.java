package com.lirmo.multitenate.controlplane.tenant.domain.port.out;

import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaVersion;

public interface RequiredSchemaVersionProvider {

  /** The newest tenant schema version the running code ships a migration for. */
  SchemaVersion required();
}
