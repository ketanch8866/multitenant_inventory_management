package com.lirmo.multitenate.controlplane.tenant.domain.model;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import lombok.Builder;
import lombok.Getter;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

@Getter
@Builder(toBuilder = true)
public final class Tenant {

  private static final int MAX_PROVISIONING_ATTEMPTS = 5;
  private static final Duration RETRY_COOLDOWN = Duration.ofSeconds(30);
  private final String id;
  private final Instant createdAt;
  private final String createdBy;
  private final Instant updatedAt;
  private final String updatedBy;
  private final Boolean deleted;
  private final String companyName;
  private final String companyCode;
  private final String email;
  private final TenantSlug slug;
  private final DbName dbName;
  private final String shardId;
  private final TenantStatus status;
  private final String provisioningError;
  private final String adminUsername;
  private final String adminEmail;
  private final String adminFullName;
  private final String adminPasswordHash;
  private final Long version;
  @Builder.Default
  private final int provisioningAttempts = 0;
  private final Instant lastProvisioningAttemptAt;

  public void validate() {
    if (companyName == null || companyName.isBlank()) {
      throw TenantDomainException.blankName();
    }
    Objects.requireNonNull(companyCode, "companyCode required");
    Objects.requireNonNull(email, "email required");
    Objects.requireNonNull(slug, "slug required");
    Objects.requireNonNull(dbName, "dbName required");
    Objects.requireNonNull(shardId, "shardId required");
    Objects.requireNonNull(status, "status required");
    Objects.requireNonNull(adminUsername, "adminUsername required");
    Objects.requireNonNull(adminEmail, "adminEmail required");
    Objects.requireNonNull(adminFullName, "adminFullName required");
    Objects.requireNonNull(adminPasswordHash, "adminPasswordHash required");
  }

  public Tenant markActiveAfterProvisioning() {
    ensureTransition(EnumSet.of(TenantStatus.PROVISIONING), TenantStatus.ACTIVE);
    return toBuilder().status(TenantStatus.ACTIVE).provisioningError(null).updatedAt(Instant.now()).build();
  }

  public Tenant markFailed(final String reason) {
    ensureTransition(EnumSet.of(TenantStatus.PROVISIONING), TenantStatus.FAILED);
    return toBuilder()
        .status(TenantStatus.FAILED)
        .provisioningAttempts(this.provisioningAttempts + 1)
        .lastProvisioningAttemptAt(Instant.now())
        .provisioningError(reason)
        .updatedAt(Instant.now())
        .build();
  }

  public Tenant retryProvisioning(final String updatedBy) {
    ensureTransition(EnumSet.of(TenantStatus.FAILED), TenantStatus.PROVISIONING);
    if (this.provisioningAttempts >= MAX_PROVISIONING_ATTEMPTS) {
      throw TenantDomainException.retryLimitExceeded(this.id, this.provisioningAttempts);
    }
    if (this.lastProvisioningAttemptAt != null) {
      final Instant cooldownEndsAt = this.lastProvisioningAttemptAt.plus(RETRY_COOLDOWN);
      if (Instant.now().isBefore(cooldownEndsAt)) {
        final long secondsRemaining = Duration.between(Instant.now(), cooldownEndsAt).getSeconds() + 1;
        throw TenantDomainException.retryCooldownActive(this.id, secondsRemaining);
      }
    }
    return toBuilder()
        .status(TenantStatus.PROVISIONING)
        .provisioningError(null)
        .updatedBy(updatedBy)
        .updatedAt(Instant.now())
        .build();
  }

  public Tenant activate(final String updatedBy) {
    ensureTransition(EnumSet.of(TenantStatus.SUSPENDED, TenantStatus.INACTIVE), TenantStatus.ACTIVE);
    return toBuilder().status(TenantStatus.ACTIVE).updatedBy(updatedBy).updatedAt(Instant.now()).build();
  }

  public Tenant suspend(final String updatedBy) {
    ensureTransition(EnumSet.of(TenantStatus.ACTIVE), TenantStatus.SUSPENDED);
    return toBuilder().status(TenantStatus.SUSPENDED).updatedBy(updatedBy).updatedAt(Instant.now()).build();
  }

  public Tenant deactivate(final String updatedBy) {
    ensureTransition(EnumSet.of(TenantStatus.ACTIVE, TenantStatus.SUSPENDED), TenantStatus.INACTIVE);
    return toBuilder().status(TenantStatus.INACTIVE).updatedBy(updatedBy).updatedAt(Instant.now()).build();
  }

  public Tenant softDelete(final String deletedBy) {
    return toBuilder().deleted(true).updatedBy(deletedBy).updatedAt(Instant.now()).build();
  }

  private void ensureTransition(final Set<TenantStatus> allowedFrom, final TenantStatus to) {
    if (!allowedFrom.contains(this.status)) {
      throw TenantDomainException.invalidStateTransition(this.status.name(), to.name());
    }
  }
}
