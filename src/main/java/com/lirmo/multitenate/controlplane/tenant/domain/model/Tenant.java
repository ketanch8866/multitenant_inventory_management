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
  private static final int MAX_ERROR_LENGTH = 1000;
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

  /**
   * The step provisioning runs next, or the one that failed; nothing once the tenant is active.
   */
  private final ProvisioningStep provisioningStep;

  /**
   * Which worker holds the tenant and until when: a dead worker's claim simply runs out.
   */
  private final String provisioningLeaseOwner;
  private final Instant provisioningLeaseUntil;

  private final Instant activatedAt;

  private static String describe(final String reason) {
    if (reason == null || reason.isBlank()) {
      return "unknown error";
    }
    return reason.length() <= MAX_ERROR_LENGTH ? reason : reason.substring(0, MAX_ERROR_LENGTH);
  }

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
    if (status == TenantStatus.PROVISIONING || status == TenantStatus.FAILED) {
      Objects.requireNonNull(adminPasswordHash, "adminPasswordHash required until the admin user exists");
    }
  }

  /**
   * The step a provisioning worker runs next: the recorded one, or the first for a tenant that never started.
   */
  public ProvisioningStep stepToRun() {
    return this.provisioningStep != null ? this.provisioningStep : ProvisioningStep.first();
  }

  /**
   * Records that {@code done} has finished. The tenant moves on to the next step; after the last one it becomes
   * active, and the admin password hash, which was only here to seed the admin user, is dropped.
   */
  public Tenant completeStep(final ProvisioningStep done, final Instant at) {
    ensureTransition(EnumSet.of(TenantStatus.PROVISIONING), TenantStatus.PROVISIONING);
    if (stepToRun() != done) {
      throw TenantDomainException.unexpectedProvisioningStep(this.id, stepToRun().name(), done.name());
    }
    return done.next()
        .map(next -> toBuilder().provisioningStep(next).updatedAt(at).build())
        .orElseGet(() -> toBuilder()
            .status(TenantStatus.ACTIVE)
            .provisioningStep(null)
            .provisioningError(null)
            .adminPasswordHash(null)
            .provisioningLeaseOwner(null)
            .provisioningLeaseUntil(null)
            .activatedAt(at)
            .updatedAt(at)
            .build());
  }

  /**
   * Records that {@code failed} did not work. The step stays recorded, so a retry resumes exactly there.
   */
  public Tenant fail(final ProvisioningStep failed, final String reason, final Instant at) {
    ensureTransition(EnumSet.of(TenantStatus.PROVISIONING), TenantStatus.FAILED);
    return toBuilder()
        .status(TenantStatus.FAILED)
        .provisioningStep(failed)
        .provisioningAttempts(this.provisioningAttempts + 1)
        .lastProvisioningAttemptAt(at)
        .provisioningError(describe(reason))
        .provisioningLeaseOwner(null)
        .provisioningLeaseUntil(null)
        .updatedAt(at)
        .build();
  }

  public Tenant retryProvisioning(final String updatedBy, final Instant now) {
    ensureTransition(EnumSet.of(TenantStatus.FAILED), TenantStatus.PROVISIONING);
    if (this.provisioningAttempts >= MAX_PROVISIONING_ATTEMPTS) {
      throw TenantDomainException.retryLimitExceeded(this.id, this.provisioningAttempts);
    }
    if (this.lastProvisioningAttemptAt != null) {
      final Instant cooldownEndsAt = this.lastProvisioningAttemptAt.plus(RETRY_COOLDOWN);
      if (now.isBefore(cooldownEndsAt)) {
        final long secondsRemaining = Duration.between(now, cooldownEndsAt).getSeconds() + 1;
        throw TenantDomainException.retryCooldownActive(this.id, secondsRemaining);
      }
    }
    return toBuilder()
        .status(TenantStatus.PROVISIONING)
        .provisioningError(null)
        .provisioningLeaseOwner(null)
        .provisioningLeaseUntil(null)
        .updatedBy(updatedBy)
        .updatedAt(now)
        .build();
  }

  /**
   * The tenant as it is once its provisioning has been given up on: deleted, with nothing left to seed. Only a tenant
   * whose provisioning failed and that was never active qualifies, and only when its database is one the provisioning
   * worker created (an opaque name). Anything else may hold data that matters and is removed by hand.
   */
  public Tenant abandonProvisioning(final String updatedBy, final Instant at) {
    if (this.status != TenantStatus.FAILED) {
      throw TenantDomainException.cannotAbandon(this.id, "its provisioning has not failed");
    }
    if (this.activatedAt != null) {
      throw TenantDomainException.cannotAbandon(this.id, "it was active once, so its data may matter");
    }
    if (!this.dbName.isOpaque()) {
      throw TenantDomainException.cannotAbandon(
          this.id, "its database was not created by the provisioning worker and has to be removed by hand");
    }
    return toBuilder()
        .deleted(true)
        .adminPasswordHash(null)
        .provisioningLeaseOwner(null)
        .provisioningLeaseUntil(null)
        .updatedBy(updatedBy)
        .updatedAt(at)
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
