package com.lirmo.multitenate.configuration.persistence;

import com.lirmo.multitenate.configuration.tenantConfig.SpringCurrentTenantIdentifierResolver;
import com.lirmo.multitenate.controlplane.tenant.application.usecases.support.TenantConnectionAdmission;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.ShardRepository;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.TenantRepository;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantDataSourceRegistry;
import com.lirmo.multitenate.controlplane.tenant.infrastructure.datasource.TenantRoutingDataSource;
import com.lirmo.multitenate.shared.transaction.TransactionManagers;
import lombok.RequiredArgsConstructor;
import org.hibernate.cfg.AvailableSettings;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.jpa.EntityManagerFactoryBuilder;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.util.Map;


@Configuration
@RequiredArgsConstructor
@EnableJpaRepositories(basePackages = PersistenceConstants.DATA_PLANE_PACKAGE, entityManagerFactoryRef = "tenantEntityManagerFactory", transactionManagerRef = TransactionManagers.TENANT)
@EntityScan(basePackages = PersistenceConstants.DATA_PLANE_PACKAGE)
public class TenantPersistenceConfig {

  private final PersistenceUnitBuilder persistenceUnitBuilder;

  @Bean
  public DataSource tenantRoutingDataSource(
      final TenantDataSourceRegistry registry,
      final TenantRepository tenantRepository,
      final ShardRepository shardRepository,
      final TenantConnectionAdmission admission) {

    return new TenantRoutingDataSource(
        registry,
        tenantRepository,
        shardRepository,
        admission);
  }

  @Bean("tenantEntityManagerFactory")
  public LocalContainerEntityManagerFactoryBean tenantEntityManagerFactory(
      final EntityManagerFactoryBuilder builder,
      @Qualifier("tenantRoutingDataSource") final DataSource tenantRoutingDataSource,
      final SpringCurrentTenantIdentifierResolver resolver) {
    final Map<String, Object> overrides = Map.of(
        "hibernate.hbm2ddl.auto", "none",
        "hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect",
        "hibernate.temp.use_jdbc_metadata_defaults", "false",
        AvailableSettings.MULTI_TENANT_IDENTIFIER_RESOLVER, resolver);

    return persistenceUnitBuilder.buildEntityManagerFactory(
        builder,
        tenantRoutingDataSource,
        PersistenceConstants.TENANT_PERSISTENCE_UNIT,
        PersistenceConstants.DATA_PLANE_PACKAGE,
        overrides);
  }

  @Bean(TransactionManagers.TENANT)
  public PlatformTransactionManager tenantTransactionManager(
      final LocalContainerEntityManagerFactoryBean tenantEntityManagerFactory) {

    return persistenceUnitBuilder.buildTransactionManager(
        tenantEntityManagerFactory);
  }
}