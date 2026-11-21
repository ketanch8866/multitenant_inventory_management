package com.lirmo.multitenate.shared.transaction;

import com.lirmo.multitenate.testsupport.PostgresTestSupport;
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
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Two real databases, two real transaction managers named like the application's, and a probe that reports which
 * database has a transaction bound to the current thread. This is the proof that a data-plane transaction never
 * holds a master connection (and the reverse). The application's managers are JPA ones on the same data sources,
 * which bind them the same way.
 */
class TransactionPlaneBindingIT {

  private static DataSource master;
  private static DataSource tenant;
  private static AnnotationConfigApplicationContext context;
  private static Probe probe;

  @BeforeAll
  static void start() {
    master = PostgresTestSupport.newDatabase("planemaster");
    tenant = PostgresTestSupport.newDatabase("planetenant");
    context = new AnnotationConfigApplicationContext();
    context.registerBean("masterDataSource", DataSource.class, () -> master);
    context.registerBean("tenantDataSource", DataSource.class, () -> tenant);
    context.register(PlaneConfig.class);
    context.refresh();
    probe = context.getBean(Probe.class);
  }

  @AfterAll
  static void stop() {
    context.close();
  }

  @Test
  void aTenantTransactionBindsTheTenantDatabaseAndNeverTheMasterOne() {
    final PlaneState state = probe.insideTenantTransaction();

    assertTrue(state.tenantBound());
    assertFalse(state.masterBound());
    assertFalse(state.readOnly());
  }

  @Test
  void aReadOnlyTenantTransactionIsReadOnlyAndStillTenantOnly() {
    final PlaneState state = probe.insideReadOnlyTenantTransaction();

    assertTrue(state.tenantBound());
    assertFalse(state.masterBound());
    assertTrue(state.readOnly());
  }

  @Test
  void aControlPlaneTransactionBindsTheMasterDatabaseAndNeverTheTenantOne() {
    final PlaneState state = probe.insideControlPlaneTransaction();

    assertTrue(state.masterBound());
    assertFalse(state.tenantBound());
  }

  @Test
  void withoutAnAnnotationNoTransactionIsOpenOnEitherDatabase() {
    final PlaneState state = probe.withoutTransaction();

    assertFalse(state.masterBound());
    assertFalse(state.tenantBound());
  }

  /** Which databases have a transaction bound to the calling thread. */
  public record PlaneState(boolean masterBound, boolean tenantBound, boolean readOnly) {

    static PlaneState current() {
      return new PlaneState(
          TransactionSynchronizationManager.hasResource(master),
          TransactionSynchronizationManager.hasResource(tenant),
          TransactionSynchronizationManager.isCurrentTransactionReadOnly());
    }
  }

  public static class Probe {

    @TenantTransactional
    public PlaneState insideTenantTransaction() {
      return PlaneState.current();
    }

    @TenantTransactional(readOnly = true)
    public PlaneState insideReadOnlyTenantTransaction() {
      return PlaneState.current();
    }

    @ControlPlaneTransactional
    public PlaneState insideControlPlaneTransaction() {
      return PlaneState.current();
    }

    public PlaneState withoutTransaction() {
      return PlaneState.current();
    }
  }

  @Configuration
  @EnableTransactionManagement(proxyTargetClass = true)
  static class PlaneConfig {

    @Bean(TransactionManagers.MASTER)
    PlatformTransactionManager masterTransactionManager(@Qualifier("masterDataSource") final DataSource masterDataSource) {
      return new DataSourceTransactionManager(masterDataSource);
    }

    @Bean(TransactionManagers.TENANT)
    PlatformTransactionManager tenantTransactionManager(@Qualifier("tenantDataSource") final DataSource tenantDataSource) {
      return new DataSourceTransactionManager(tenantDataSource);
    }

    @Bean
    Probe probe() {
      return new Probe();
    }
  }
}
