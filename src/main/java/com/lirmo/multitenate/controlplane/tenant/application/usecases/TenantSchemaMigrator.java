package com.lirmo.multitenate.controlplane.tenant.application.usecases;

import com.lirmo.multitenate.controlplane.tenant.domain.model.*;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.GetSchemaStatusUseCase;
import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.MigrateTenantSchemasUseCase;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Brings every active tenant database up to the schema this code needs, a bounded number at a time. Safe to run on
 * several instances at once: the port takes a per-database lock, and an instance that finds a tenant locked simply
 * moves on. Nothing is recorded for a tenant whose attempt was cut short by shutdown, so a stopped run leaves no
 * state behind for the next one to trip over.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TenantSchemaMigrator implements MigrateTenantSchemasUseCase, GetSchemaStatusUseCase {

  private static final int MAX_LISTED_FAILURES = 100;
  private static final int MAX_ERROR_LENGTH = 1_000;

  private final TenantSchemaStateRepository states;
  private final TenantSchemaPort schemas;
  private final TenantAccessPort access;
  private final RequiredSchemaVersionProvider requiredVersion;
  private final SchemaMigrationMetrics metrics;
  private final SchemaMigrationPolicy policy;
  private final Clock clock;
  private final AtomicBoolean running = new AtomicBoolean(false);

  private static boolean wasInterrupted(final Throwable failure) {
    if (Thread.currentThread().isInterrupted()) {
      return true;
    }
    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof InterruptedException) {
        return true;
      }
    }
    return false;
  }

  private static String describe(final Throwable failure) {
    final String message = failure.getClass().getSimpleName() + ": " + failure.getMessage();
    return message.length() <= MAX_ERROR_LENGTH ? message : message.substring(0, MAX_ERROR_LENGTH);
  }

  @Override
  public MigrationReport migratePending() {
    if (!this.running.compareAndSet(false, true)) {
      return MigrationReport.inProgress();
    }
    try {
      return runOnce();
    } finally {
      this.running.set(false);
    }
  }

  @Override
  public boolean startInBackground() {
    if (!this.running.compareAndSet(false, true)) {
      return false;
    }
    Thread.ofVirtual().name("tenant-schema-run").start(this::runInBackground);
    return true;
  }

  @Override
  public MigrationOutcome migrateOne(final String tenantId, final TenantMigrationTarget target) {
    final MigrationOutcome outcome = prepare(tenantId, target);
    if (outcome instanceof MigrationOutcome.Migrated migrated) {
      this.states.recordMigrated(tenantId, migrated.version(), this.clock.instant());
    }
    return outcome;
  }

  @Override
  public SchemaStatusReport status() {
    final SchemaVersion required = this.requiredVersion.required();
    final List<TenantSchemaCandidate> all = this.states.findActiveCandidates();
    final int behind = (int) all.stream().filter(candidate -> candidate.needsWork(required)).count();
    final List<TenantSchemaCandidate> failed = all.stream()
        .filter(candidate -> candidate.status() == SchemaMigrationStatus.FAILED)
        .toList();
    final List<SchemaStatusReport.FailedTenant> failures = failed.stream()
        .limit(MAX_LISTED_FAILURES)
        .map(candidate -> new SchemaStatusReport.FailedTenant(
            candidate.tenantId(), candidate.attempts(), candidate.lastError(), candidate.lastAttemptAt()))
        .toList();
    return new SchemaStatusReport(required, all.size(), all.size() - behind, behind, failed.size(), failures);
  }

  private void runInBackground() {
    try {
      runOnce();
    } catch (final RuntimeException e) {
      log.error("Tenant schema run failed", e);
    } finally {
      this.running.set(false);
    }
  }

  private MigrationReport runOnce() {
    final SchemaVersion required = this.requiredVersion.required();
    final Instant now = this.clock.instant();
    final List<TenantSchemaCandidate> due = this.states.findActiveCandidates().stream()
        .filter(candidate -> candidate.needsWork(required))
        .filter(candidate -> candidate.isDue(now, this.policy))
        .toList();
    this.metrics.runStarted(due.size());
    if (due.isEmpty()) {
      return new MigrationReport(false, 0, 0, 0, 0);
    }
    log.info("Tenant schema run started - due: {}, required version: {}, parallelism: {}",
        due.size(), required, this.policy.parallelism());
    final MigrationReport report = migrateInParallel(due);
    log.info("Tenant schema run finished - due: {}, migrated: {}, failed: {}, skippedLocked: {}, notReached: {}",
        report.due(), report.migrated(), report.failed(), report.skippedLocked(), report.notReached());
    return report;
  }

  private MigrationReport migrateInParallel(final List<TenantSchemaCandidate> due) {
    final Tally tally = new Tally();
    final ThreadFactory workers = Thread.ofVirtual().name("tenant-schema-", 0).factory();
    try (ExecutorService pool = Executors.newFixedThreadPool(this.policy.parallelism(), workers)) {
      for (final TenantSchemaCandidate candidate : due) {
        pool.execute(() -> migrateTenant(candidate, tally));
      }
    }
    return new MigrationReport(
        false, due.size(), tally.migrated.get(), tally.failed.get(), tally.skippedLocked.get());
  }

  private void migrateTenant(final TenantSchemaCandidate candidate, final Tally tally) {
    final Instant started = this.clock.instant();
    try {
      final MigrationOutcome outcome = prepare(candidate.tenantId(), candidate.target());
      recordOutcome(candidate.tenantId(), outcome, started, tally);
    } catch (final RuntimeException e) {
      if (wasInterrupted(e)) {
        Thread.currentThread().interrupt();
        log.warn("Tenant schema migration interrupted, nothing recorded - tenantId: {}", candidate.tenantId());
        return;
      }
      recordFailure(candidate.tenantId(), e, started, tally);
    }
  }

  /**
   * The schema first, then the tenant's database role, which needs the tables to exist.
   */
  private MigrationOutcome prepare(final String tenantId, final TenantMigrationTarget target) {
    final MigrationOutcome outcome = this.schemas.migrate(target);
    if (!(outcome instanceof MigrationOutcome.Migrated)) {
      return outcome;
    }
    final AccessOutcome accessOutcome = this.access.ensureAccess(new TenantAccessTarget(tenantId, target));
    if (accessOutcome instanceof AccessOutcome.LockedByAnotherInstance) {
      return new MigrationOutcome.LockedByAnotherInstance();
    }
    return outcome;
  }

  private void recordOutcome(
      final String tenantId, final MigrationOutcome outcome, final Instant started, final Tally tally) {
    switch (outcome) {
      case MigrationOutcome.Migrated migrated -> {
        this.states.recordMigrated(tenantId, migrated.version(), this.clock.instant());
        this.metrics.migrated(Duration.between(started, this.clock.instant()));
        tally.migrated.incrementAndGet();
      }
      case MigrationOutcome.LockedByAnotherInstance locked -> {
        log.info("Tenant schema is being migrated by another instance, skipped - tenantId: {}", tenantId);
        this.metrics.skippedLocked();
        tally.skippedLocked.incrementAndGet();
      }
    }
  }

  private void recordFailure(
      final String tenantId, final RuntimeException failure, final Instant started, final Tally tally) {
    final Instant now = this.clock.instant();
    log.warn("Tenant schema migration failed - tenantId: {}", tenantId, failure);
    this.metrics.failed(Duration.between(started, now));
    tally.failed.incrementAndGet();
    try {
      this.states.recordFailed(tenantId, describe(failure), now);
    } catch (final RuntimeException stateFailure) {
      log.error("Could not record the migration failure - tenantId: {}", tenantId, stateFailure);
    }
  }

  private static final class Tally {
    private final AtomicInteger migrated = new AtomicInteger();
    private final AtomicInteger failed = new AtomicInteger();
    private final AtomicInteger skippedLocked = new AtomicInteger();
  }
}
