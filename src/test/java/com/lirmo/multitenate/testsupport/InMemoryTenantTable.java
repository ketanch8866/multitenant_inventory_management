package com.lirmo.multitenate.testsupport;

import com.lirmo.multitenate.controlplane.tenant.domain.model.StepRecord;
import com.lirmo.multitenate.controlplane.tenant.domain.model.Tenant;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantSlug;
import com.lirmo.multitenate.controlplane.tenant.domain.model.TenantStatus;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantProvisioningQueue;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
import com.lirmo.multitenate.shared.models.PageResult;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The tenants table in memory, both as the repository the application uses and as the provisioning queue. The queue
 * keeps the rules of the SQL: a lease is held by one owner, a save needs the version it was based on, and every
 * change moves the version on.
 */
public final class InMemoryTenantTable implements TenantRepository, TenantProvisioningQueue {

  private final Map<String, Tenant> rows = new LinkedHashMap<>();
  private final List<StepRecord> records = new ArrayList<>();
  private RuntimeException failNextSave;
  private Runnable afterNextClaim;
  private boolean refuseNextQueueSave;
  private Duration lastLease;
  private int ids;

  /** Puts a tenant in as it is, version included. */
  public Tenant add(final Tenant tenant) {
    this.rows.put(tenant.getId(), tenant);
    return tenant;
  }

  public Tenant get(final String id) {
    return this.rows.get(id);
  }

  public int size() {
    return this.rows.size();
  }

  public List<StepRecord> records() {
    return this.records;
  }

  public Duration lastLease() {
    return this.lastLease;
  }

  /** The next repository save throws this, as a concurrent change would. */
  public void failNextSaveWith(final RuntimeException error) {
    this.failNextSave = error;
  }

  /** Runs once, right after the next claim: what somebody else does to the tenant in the moment between claim and read. */
  public void afterNextClaim(final Runnable action) {
    this.afterNextClaim = action;
  }

  /** The next queue save is refused, as if another worker had taken the lease. */
  public void refuseNextQueueSave() {
    this.refuseNextQueueSave = true;
  }

  @Override
  public Tenant save(final Tenant tenant) {
    if (this.failNextSave != null) {
      final RuntimeException error = this.failNextSave;
      this.failNextSave = null;
      throw error;
    }
    final String id = tenant.getId() != null ? tenant.getId() : "t" + (++this.ids);
    final Tenant existing = this.rows.get(id);
    final long version = existing == null ? 0L : existing.getVersion() + 1;
    final Tenant saved = tenant.toBuilder().id(id).version(version).build();
    this.rows.put(id, saved);
    return saved;
  }

  @Override
  public Optional<Tenant> findById(final String id) {
    return Optional.ofNullable(this.rows.get(id));
  }

  @Override
  public Optional<Tenant> findBySlugAndDeletedFalse(final TenantSlug slug) {
    return this.rows.values().stream().filter(t -> notDeleted(t) && t.getSlug().equals(slug)).findFirst();
  }

  @Override
  public Optional<Tenant> findByCompanyCodeAndDeletedFalse(final String companyCode) {
    return this.rows.values().stream().filter(t -> notDeleted(t) && t.getCompanyCode().equals(companyCode)).findFirst();
  }

  @Override
  public PageResult<Tenant> findAll(final int page, final int size) {
    final List<Tenant> all = List.copyOf(this.rows.values());
    return new PageResult<>(all, page, size, all.size(), 1);
  }

  @Override
  public boolean existsBySlugAndDeletedFalse(final TenantSlug slug) {
    return findBySlugAndDeletedFalse(slug).isPresent();
  }

  @Override
  public boolean existsByCompanyCodeAndDeletedFalse(final String companyCode) {
    return findByCompanyCodeAndDeletedFalse(companyCode).isPresent();
  }

  @Override
  public boolean existsByEmailAndDeletedFalse(final String email) {
    return this.rows.values().stream().anyMatch(t -> notDeleted(t) && t.getEmail().equals(email));
  }

  @Override
  public Optional<String> claimNext(final String owner, final Instant now, final Duration lease) {
    this.lastLease = lease;
    final Optional<Tenant> waiting = this.rows.values().stream()
        .filter(t -> t.getStatus() == TenantStatus.PROVISIONING && notDeleted(t))
        .filter(t -> t.getProvisioningLeaseUntil() == null || t.getProvisioningLeaseUntil().isBefore(now))
        .min(Comparator.comparing(Tenant::getCreatedAt).thenComparing(Tenant::getId));
    waiting.ifPresent(t -> this.rows.put(t.getId(), t.toBuilder()
        .provisioningLeaseOwner(owner)
        .provisioningLeaseUntil(now.plus(lease))
        .version(t.getVersion() + 1)
        .build()));
    if (waiting.isPresent() && this.afterNextClaim != null) {
      final Runnable action = this.afterNextClaim;
      this.afterNextClaim = null;
      action.run();
    }
    return waiting.map(Tenant::getId);
  }

  @Override
  public boolean save(final String owner, final Tenant before, final Tenant after, final StepRecord record) {
    if (this.refuseNextQueueSave) {
      this.refuseNextQueueSave = false;
      return false;
    }
    final Tenant current = this.rows.get(before.getId());
    final boolean holdsTheLease = current != null
        && current.getStatus() == TenantStatus.PROVISIONING
        && owner.equals(current.getProvisioningLeaseOwner())
        && current.getVersion().equals(before.getVersion());
    if (!holdsTheLease) {
      return false;
    }
    this.rows.put(before.getId(), after.toBuilder().version(current.getVersion() + 1).build());
    this.records.add(record);
    return true;
  }

  private static boolean notDeleted(final Tenant tenant) {
    return !Boolean.TRUE.equals(tenant.getDeleted());
  }
}
