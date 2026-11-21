package com.lirmo.multitenate.shared.exception;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantSchemaOutdatedException;
import com.lirmo.multitenate.shared.response.ApiError;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.transaction.CannotCreateTransactionException;

import java.sql.SQLException;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * A data-plane transaction is the first thing that reaches the tenant router, so whatever the router throws for a
 * suspended or unknown tenant arrives wrapped in {@link CannotCreateTransactionException}. Clients must still get the
 * status the unwrapped error would have given them.
 */
class GlobalExceptionHandlerTest {

  private static final String OPEN_FAILED = "Could not open JPA EntityManager for transaction";

  private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
  private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/products");

  @Test
  void aSuspendedTenantIsStillAConflictWhenTheTransactionCannotOpen() {
    final TenantDomainException suspended = TenantDomainException.invalidStateTransition("SUSPENDED", "ACTIVE");

    final ResponseEntity<ApiError> response = handle(suspended);

    assertEquals(409, response.getStatusCode().value());
    assertEquals(suspended.getMessage(), response.getBody().message());
  }

  @Test
  void anUnknownTenantIsStillNotFoundWhenTheTransactionCannotOpen() {
    final ResourceNotFoundException unknown = new ResourceNotFoundException("Tenant not found: t-1");

    final ResponseEntity<ApiError> response = handle(unknown);

    assertEquals(404, response.getStatusCode().value());
    assertEquals(unknown.getMessage(), response.getBody().message());
  }

  @Test
  void aBusinessErrorBuriedInTheCauseChainIsFoundToo() {
    final ResourceNotFoundException unknown = new ResourceNotFoundException("Tenant not found: t-1");

    final ResponseEntity<ApiError> response = handle(new IllegalStateException("driver wrapper", unknown));

    assertEquals(404, response.getStatusCode().value());
  }

  @Test
  void anUnreachableDatabaseStaysAServerErrorAndLeaksNothing() {
    final ResponseEntity<ApiError> response = handle(new SQLException("connection to 10.0.0.5:5432 refused"));

    assertEquals(500, response.getStatusCode().value());
    assertEquals("An unexpected error occurred.", response.getBody().message());
    assertFalse(response.getBody().toString().contains("10.0.0.5"));
  }

  @Test
  void aMissingTenantContextStaysAServerError() {
    final ResponseEntity<ApiError> response = handle(new IllegalStateException("No tenant context set."));

    assertEquals(500, response.getStatusCode().value());
  }

  @Test
  void aTenantWhoseSchemaIsBehindAnswers503WithRetryAfterEvenWhenTheTransactionCannotOpen() {
    final TenantSchemaOutdatedException behind = new TenantSchemaOutdatedException(Duration.ofSeconds(30));

    final ResponseEntity<ApiError> response = handle(behind);

    assertEquals(503, response.getStatusCode().value());
    assertEquals("30", response.getHeaders().getFirst("Retry-After"));
    assertEquals(behind.getMessage(), response.getBody().message());
  }

  @Test
  void anUnavailableServiceOnItsOwnAnswers503WithRetryAfter() {
    final ResponseEntity<ApiError> response =
        this.handler.handleServiceUnavailable(new TenantSchemaOutdatedException(Duration.ofSeconds(45)), this.request);

    assertEquals(503, response.getStatusCode().value());
    assertEquals("45", response.getHeaders().getFirst("Retry-After"));
  }

  @Test
  void retryAfterIsNeverLessThanOneSecond() {
    final ResponseEntity<ApiError> response =
        this.handler.handleServiceUnavailable(new TenantSchemaOutdatedException(Duration.ZERO), this.request);

    assertEquals("1", response.getHeaders().getFirst("Retry-After"));
  }

  private ResponseEntity<ApiError> handle(final Throwable cause) {
    return this.handler.handleCannotCreateTransaction(new CannotCreateTransactionException(OPEN_FAILED, cause), this.request);
  }
}
