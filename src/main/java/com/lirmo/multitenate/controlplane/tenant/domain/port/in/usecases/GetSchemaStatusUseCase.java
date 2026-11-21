package com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases;

import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaStatusReport;

public interface GetSchemaStatusUseCase {

  SchemaStatusReport status();
}
