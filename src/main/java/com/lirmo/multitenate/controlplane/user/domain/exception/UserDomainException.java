package com.lirmo.multitenate.controlplane.user.domain.exception;

import com.lirmo.multitenate.shared.exception.DomainException;

public final class UserDomainException extends DomainException {

  private UserDomainException(String message) {
    super(message);
  }

  public static UserDomainException invalidEmail(String raw) {
    return new UserDomainException("Invalid email format: '%s'".formatted(raw));
  }

  public static UserDomainException duplicateEmail(String email) {
    return new UserDomainException("An account with email '%s' already exists".formatted(email));
  }

  public static UserDomainException duplicateUsername(String username) {
    return new UserDomainException("Username '%s' is already taken in this tenant".formatted(username));
  }

  public static UserDomainException blankPasswordHash() {
    return new UserDomainException("Password hash must not be blank");
  }

  public static UserDomainException passwordTooShort(final int minPasswordLength) {
    return new UserDomainException(
        "Password must be at least %d characters long.".formatted(minPasswordLength));
  }

  public static UserDomainException passwordRequired() {
    return new UserDomainException("Password must not be blank.");
  }

  public static UserDomainException newPasswordSameAsCurrent() {
    return new UserDomainException("New password cannot be the same as the current password.");
  }

  public static UserDomainException missingCurrentPassword() {
    return new UserDomainException("Current password is required to change your own password");
  }

}