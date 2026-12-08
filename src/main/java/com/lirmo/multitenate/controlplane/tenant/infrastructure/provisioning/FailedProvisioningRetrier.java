package com.lirmo.multitenate.controlplane.tenant.infrastructure.provisioning;

import com.lirmo.multitenate.controlplane.tenant.domain.port.in.usecases.RetryProvisioningUseCase;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.util.List;

/**
 * Finds tenants whose provisioning failed and retries them through the same use case a platform admin's retry goes
 * through, so every rule of a manual retry holds: the cooldown, the limit on attempts, and the step it carries on from.
 * A tenant waits longer after each failure (the base backoff, doubled each time), so a shard that is down for a minute
 * is not hammered, and one that needs a person stops being retried after {@code maxAttempts}.
 */
@Component
@Slf4j
public class FailedProvisioningRetrier {

  private static final String UPDATED_BY = "system:auto-retry";

  private static final String CANDIDATES_SQL = """
      SELECT id FROM tenants
       WHERE status = 'FAILED' AND deleted = FALSE
         AND provisioning_attempts < :maxAttempts
         AND last_provisioning_attempt_at
             + (:baseSeconds * power(2, provisioning_attempts - 1)) * INTERVAL '1 second' <= now()
       ORDER BY last_provisioning_attempt_at
       LIMIT :batch
      """;

  private final ProvisioningAutoRetryProperties properties;
  private final RetryProvisioningUseCase retry;
  private final JdbcClient jdbc;

  public FailedProvisioningRetrier(
      final ProvisioningAutoRetryProperties properties,
      final RetryProvisioningUseCase retry,
      @Qualifier("masterDataSource") final DataSource masterDataSource) {
    this.properties = properties;
    this.retry = retry;
    this.jdbc = JdbcClient.create(masterDataSource);
  }

  @Scheduled(initialDelayString = "${app.tenant.provisioning.auto-retry.initial-delay:PT1M}",
      fixedDelayString = "${app.tenant.provisioning.auto-retry.interval:PT30S}")
  public void retryFailedTenants() {
    if (!this.properties.enabled()) {
      return;
    }
    candidates().forEach(this::retryOne);
  }

  private List<String> candidates() {
    return this.jdbc.sql(CANDIDATES_SQL)
        .param("maxAttempts", this.properties.maxAttempts())
        .param("baseSeconds", this.properties.baseBackoff().toSeconds())
        .param("batch", this.properties.batch())
        .query(String.class)
        .list();
  }

  private void retryOne(final String tenantId) {
    try {
      this.retry.retryProvisioning(tenantId, UPDATED_BY);
      log.info("Retrying provisioning of tenant [{}] automatically", tenantId);
    } catch (final RuntimeException e) {
      log.info("Automatic retry of tenant [{}] skipped: {}", tenantId, e.getMessage());
    }
  }
}
