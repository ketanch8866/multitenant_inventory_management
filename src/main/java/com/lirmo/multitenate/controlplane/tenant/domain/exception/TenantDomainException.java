package com.lirmo.multitenate.controlplane.tenant.domain.exception;


import com.lirmo.multitenate.shared.exception.DomainException;

public final class TenantDomainException extends DomainException {

  private TenantDomainException(String message) {
    super(message);
  }

  public static TenantDomainException invalidSlug(String slug) {
    return new TenantDomainException(
        "Invalid tenant slug: '%s' (must be lowercase alphanumeric with single hyphens, 3-55 chars)"
            .formatted(slug));
  }

  public static TenantDomainException invalidDbName(String dbName) {
    return new TenantDomainException("Invalid database name generated: " + dbName);
  }

  public static TenantDomainException duplicateSlug(String slug) {
    return new TenantDomainException("Tenant with slug '%s' already exists".formatted(slug));
  }

  public static TenantDomainException blankName() {
    return new TenantDomainException("Tenant name must not be blank");
  }

  public static TenantDomainException invalidStateTransition(String from, String to) {
    return new TenantDomainException(
        "Cannot transition tenant from status '%s' to '%s'".formatted(from, to));
  }

  public static TenantDomainException duplicateCompanyCode(String companyCode) {
    return new TenantDomainException("Tenant with company code '%s' already exists".formatted(companyCode));
  }

  public static TenantDomainException duplicateEmail(String email) {
    return new TenantDomainException("Tenant with email '%s' already exists".formatted(email));
  }

  public static TenantDomainException retryLimitExceeded(String tenantId, int attempts) {
    return new TenantDomainException(
        "Tenant '%s' has failed provisioning %d times and has reached the retry limit. "
            + "Manual investigation is required before retrying again.".formatted(tenantId, attempts));
  }

  public static TenantDomainException retryCooldownActive(String tenantId, long secondsRemaining) {
    return new TenantDomainException(
        "Tenant '%s' was retried too recently. Please wait %d more second(s) before retrying again."
            .formatted(tenantId, secondsRemaining));
  }

  public static TenantDomainException concurrentRetryDetected(String tenantId) {
    return new TenantDomainException(
        "Tenant '%s' is already being retried by another request. Please refresh and try again."
            .formatted(tenantId));
  }

  public static TenantDomainException invalidShardConfiguration(String reason) {
    return new TenantDomainException("Invalid shard configuration: " + reason);
  }

  public static TenantDomainException noShardCapacityAvailable() {
    return new TenantDomainException(
        "No shard with available capacity found. All active shards are full — "
            + "add a new shard or raise max_tenants on an existing one.");
  }

  public static TenantDomainException shardNotFound(String shardId) {
    return new TenantDomainException("Shard not found: " + shardId);
  }

  public static TenantDomainException unexpectedProvisioningStep(String tenantId, String expected, String actual) {
    return new TenantDomainException(
        "Tenant '%s' is waiting for provisioning step %s, not %s".formatted(tenantId, expected, actual));
  }

  public static TenantDomainException cannotAbandon(String tenantId, String reason) {
    return new TenantDomainException("Tenant '%s' cannot be abandoned: %s".formatted(tenantId, reason));
  }

  public static TenantDomainException databaseNotEmpty(String tenantId, String table) {
    return new TenantDomainException(
        "The database of tenant '%s' is not empty (table %s has rows), so it was left in place".formatted(tenantId, table));
  }
}
