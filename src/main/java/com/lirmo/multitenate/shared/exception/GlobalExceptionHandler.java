package com.lirmo.multitenate.shared.exception;

import com.lirmo.multitenate.shared.response.ApiError;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

  /* ---------- Validation (400) ---------- */

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiError> handleValidation(final MethodArgumentNotValidException ex,
                                                   final HttpServletRequest request) {
    final List<String> details = ex.getBindingResult().getFieldErrors().stream()
        .map(FieldError::getDefaultMessage)
        .toList();
    return build(HttpStatus.BAD_REQUEST, "Validation failed.", request, details);
  }

  @ExceptionHandler(org.springframework.web.bind.MissingRequestHeaderException.class)
  public ResponseEntity<ApiError> handleMissingHeader(
      final org.springframework.web.bind.MissingRequestHeaderException ex, final HttpServletRequest request) {
    return build(HttpStatus.BAD_REQUEST,
        "Missing required header: " + ex.getHeaderName() + ".", request);
  }

  /* ---------- Authentication - "who are you?" failures (401) ---------- */

  @ExceptionHandler({
      AuthenticationException.class,
      JwtException.class,
      UnauthorizedException.class,
      UsernameNotFoundException.class
  })
  public ResponseEntity<ApiError> handleUnauthorized(final Exception ex, final HttpServletRequest request) {
    return build(HttpStatus.UNAUTHORIZED, ex.getMessage(), request);
  }

  /* ---------- Authorization - "you can't do that" failures (403) ---------- */

  @ExceptionHandler({
      AuthorizationDeniedException.class,
      AccessDeniedException.class
  })
  public ResponseEntity<ApiError> handleForbidden(final Exception ex, final HttpServletRequest request) {
    return build(HttpStatus.FORBIDDEN, ex.getMessage(), request);
  }

  /* ---------- Resource Not Found (404) ---------- */

  @ExceptionHandler(ResourceNotFoundException.class)
  public ResponseEntity<ApiError> handleNotFound(final ResourceNotFoundException ex, final HttpServletRequest request) {
    return build(HttpStatus.NOT_FOUND, ex.getMessage(), request);
  }

  /* ---------- Conflict (409) ---------- */

  @ExceptionHandler(RuntimeConflictException.class)
  public ResponseEntity<ApiError> handleConflict(final RuntimeConflictException ex, final HttpServletRequest request) {
    return build(HttpStatus.CONFLICT, ex.getMessage(), request);
  }

  @ExceptionHandler(DomainException.class)
  public ResponseEntity<ApiError> handleDomain(final DomainException ex, final HttpServletRequest request) {
    return build(HttpStatus.CONFLICT, ex.getMessage(), request);
  }

  /* ---------- A tenant transaction could not be opened ---------- */

  /**
   * The tenant router first runs when a data-plane transaction begins, so a missing or inactive tenant now arrives here
   * wrapped by Spring. A known business error in the cause chain keeps its own status; anything else means the database
   * could not be reached and stays a 500.
   */
  @ExceptionHandler(CannotCreateTransactionException.class)
  public ResponseEntity<ApiError> handleCannotCreateTransaction(final CannotCreateTransactionException ex,
                                                                final HttpServletRequest request) {
    for (Throwable cause = ex.getCause(); cause != null; cause = cause.getCause()) {
      if (cause instanceof ResourceNotFoundException notFound) {
        return handleNotFound(notFound, request);
      }
      if (cause instanceof DomainException domain) {
        return handleDomain(domain, request);
      }
      if (cause instanceof ServiceUnavailableException unavailable) {
        return handleServiceUnavailable(unavailable, request);
      }
    }
    return handleUnexpected(ex, request);
  }

  /* ---------- Temporarily unavailable (503) ---------- */

  @ExceptionHandler(ServiceUnavailableException.class)
  public ResponseEntity<ApiError> handleServiceUnavailable(final ServiceUnavailableException ex,
                                                           final HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
        .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
        .body(ApiError.of(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), request.getRequestURI()));
  }

  /* ---------- Unexpected (500) ---------- */

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ApiError> handleUnexpected(final Exception ex, final HttpServletRequest request) {
    log.error("Unhandled exception on [{}]", request.getRequestURI(), ex);
    return build(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.", request);
  }

  @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
  public ResponseEntity<ApiError> handleDataIntegrityViolation(
      final org.springframework.dao.DataIntegrityViolationException ex, final HttpServletRequest request) {
    log.warn("Data integrity violation on [{}]: {}", request.getRequestURI(), ex.getMessage());
    return build(HttpStatus.CONFLICT, "This value conflicts with an existing record.",
        request, null);
  }
  /* ---------- Helpers ---------- */

  private ResponseEntity<ApiError> build(final HttpStatus status, final String message,
                                         final HttpServletRequest request) {
    return build(status, message, request, null);
  }

  private ResponseEntity<ApiError> build(final HttpStatus status, final String message,
                                         final HttpServletRequest request, final List<String> details) {
    return ResponseEntity.status(status).body(ApiError.of(status, message, request.getRequestURI(), details));
  }

}