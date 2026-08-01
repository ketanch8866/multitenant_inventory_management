package com.lirmo.multitenate.controlplane.authentication.models;

import com.lirmo.multitenate.controlplane.user.domain.model.UserRole;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;

public record AuthenticatedUser(

    String id,
    String tenantId,

    String username,
    String password,

    Set<UserRole> roles,

    String fullName,

    boolean enabled

) implements UserDetails {

  @Override
  public Collection<? extends GrantedAuthority> getAuthorities() {

    return Optional.ofNullable(this.roles)
        .orElseGet(Set::of)
        .stream()
        .map(UserRole::name)
        .map(SimpleGrantedAuthority::new)
        .toList();
  }

  @Override
  public String getPassword() {
    return password;
  }

  @Override
  public String getUsername() {
    return username;
  }

  @Override
  public boolean isAccountNonExpired() {
    return enabled;
  }

  @Override
  public boolean isAccountNonLocked() {
    return enabled;
  }

  @Override
  public boolean isCredentialsNonExpired() {
    return enabled;
  }

  @Override
  public boolean isEnabled() {
    return enabled;
  }

}
