package com.lirmo.multitenate.controlplane.authentication.application.service;

import com.lirmo.multitenate.configuration.tenantConfig.TenantContext;
import com.lirmo.multitenate.controlplane.authentication.domain.port.out.AuthUserLookupPort;
import com.lirmo.multitenate.controlplane.authentication.models.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class  CustomUserDetailsService implements UserDetailsService {

  private final AuthUserLookupPort userLookupPort;

  @Override
  public UserDetails loadUserByUsername(final String username) throws UsernameNotFoundException {
    final String tenantId = TenantContext.getCurrentTenant();
    return this.userLookupPort.findByUsername(tenantId, username)
        .orElseThrow(() -> new UsernameNotFoundException("Invalid username or password"));
  }

  public AuthenticatedUser loadUserById(final String tenantId, final String userId) {
    return this.userLookupPort.findById(tenantId, userId)
        .orElseThrow(() -> new UsernameNotFoundException("User no longer exists"));
  }
}
