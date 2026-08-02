package com.lirmo.multitenate.controlplane.authentication.domain.port.out;

import java.util.Optional;

public interface TenantLookupPort {

  Optional<String> resolveActiveTenantId(String companyCode);
}
