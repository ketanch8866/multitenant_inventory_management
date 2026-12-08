package com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases;

public interface ProvisionTenantsUseCase {
  boolean provisionNext(String owner);
}
