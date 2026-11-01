package com.lirmo.multitenate.controlplane.authentication.application.service;

import com.lirmo.multitenate.controlplane.authentication.application.service.support.RefreshTokenCodec;
import com.lirmo.multitenate.controlplane.authentication.configuration.JwtProperties;
import com.lirmo.multitenate.controlplane.authentication.domain.models.ClientContext;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshPrincipal;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRotation;
import com.lirmo.multitenate.controlplane.authentication.domain.models.RefreshTokenRotation.Reason;
import com.lirmo.multitenate.controlplane.authentication.domain.models.TokenClaims.PrincipalType;
import com.lirmo.multitenate.controlplane.authentication.domain.port.in.RefreshTokenUseCase;
import com.lirmo.multitenate.controlplane.authentication.domain.port.out.RefreshTokenStore;
import com.lirmo.multitenate.controlplane.authentication.infrastructure.persistence.JdbcRefreshTokenStore;
import com.lirmo.multitenate.shared.id.IdGenerator;
import com.lirmo.multitenate.shared.id.UuidV7Generator;
import com.lirmo.multitenate.testsupport.PostgresTestSupport;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * The transaction boundary on rotate, exercised through a real Spring proxy against a real PostgreSQL: exchanging the
 * old token and inserting its successor must stand or fall together. The transaction manager here is a plain JDBC one;
 * the application uses a JPA one on the same DataSource, which behaves the same for plain JDBC code.
 */
class RefreshTokenTransactionIT {

  private static final ClientContext CLIENT = new ClientContext("203.0.113.7", "JUnit");
  private static final RefreshPrincipal TENANT_USER = new RefreshPrincipal.OfTenantUser("user-1", "tenant-1");

  private static AnnotationConfigApplicationContext context;
  private static FailableIds ids;
  private static RefreshTokenUseCase useCase;

  @BeforeAll
  static void startContext() {
    final DataSource database = PostgresTestSupport.newDatabase("txn");
    Flyway.configure().dataSource(database).locations("classpath:db/migration/master").load().migrate();
    ids = new FailableIds();
    context = new AnnotationConfigApplicationContext();
    context.registerBean("masterDataSource", DataSource.class, () -> database);
    context.registerBean("ids", IdGenerator.class, () -> ids);
    context.register(TransactionTestConfig.class);
    context.refresh();
    useCase = context.getBean(RefreshTokenUseCase.class);
  }

  @AfterAll
  static void stopContext() {
    context.close();
  }

  @Test
  void aFailureWhileIssuingTheSuccessorLeavesTheTokenUsable() {
    final String rawToken = useCase.issue(TENANT_USER, CLIENT);
    ids.failOnNextCall();

    assertThrows(IllegalStateException.class,
        () -> useCase.rotate(rawToken, PrincipalType.TENANT_USER, CLIENT));

    assertInstanceOf(RefreshTokenRotation.Rotated.class,
        useCase.rotate(rawToken, PrincipalType.TENANT_USER, CLIENT));
  }

  @Test
  void reuseDetectionRevokesTheFamilyAndTheRevocationIsCommitted() {
    final String first = useCase.issue(TENANT_USER, CLIENT);
    final RefreshTokenRotation.Rotated second = assertInstanceOf(RefreshTokenRotation.Rotated.class,
        useCase.rotate(first, PrincipalType.TENANT_USER, CLIENT));

    assertEquals(new RefreshTokenRotation.Rejected(Reason.REUSE_DETECTED),
        useCase.rotate(first, PrincipalType.TENANT_USER, CLIENT));

    assertEquals(new RefreshTokenRotation.Rejected(Reason.REVOKED),
        useCase.rotate(second.newRawToken(), PrincipalType.TENANT_USER, CLIENT));
  }

  /** Real UUIDv7 ids, except that a test can make the next one fail. */
  private static final class FailableIds implements IdGenerator {

    private final IdGenerator real = new UuidV7Generator(Clock.systemUTC());
    private final AtomicBoolean failNext = new AtomicBoolean();

    void failOnNextCall() {
      this.failNext.set(true);
    }

    @Override
    public UUID newId() {
      if (this.failNext.getAndSet(false)) {
        throw new IllegalStateException("simulated failure while creating the successor");
      }
      return this.real.newId();
    }
  }

  @Configuration
  @EnableTransactionManagement
  static class TransactionTestConfig {

    @Bean
    PlatformTransactionManager masterTransactionManager(@Qualifier("masterDataSource") final DataSource masterDataSource) {
      return new DataSourceTransactionManager(masterDataSource);
    }

    @Bean
    RefreshTokenStore refreshTokenStore(@Qualifier("masterDataSource") final DataSource masterDataSource) {
      return new JdbcRefreshTokenStore(masterDataSource);
    }

    @Bean
    RefreshTokenUseCase refreshTokenService(final RefreshTokenStore store, final IdGenerator ids) {
      return new RefreshTokenService(store, new RefreshTokenCodec(), ids, jwtProperties(), Clock.systemUTC());
    }

    private static JwtProperties jwtProperties() {
      return JwtProperties.builder()
          .privateKeyPem("not-used")
          .publicKeyPem("not-used")
          .accessTokenExpiration(Duration.ofMinutes(15))
          .refreshTokenExpiration(Duration.ofDays(30))
          .build();
    }
  }
}
