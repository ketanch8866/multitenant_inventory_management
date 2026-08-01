package com.lirmo.multitenate.configuration.persistence;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.boot.jpa.EntityManagerFactoryBuilder;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.util.Map;

/**
 * Control-plane persistence: User and Tenant data ALWAYS live in the master
 * database, regardless of TenantContext. Deliberately isolated from tenant
 * routing — see TenantPersistenceConfig, and Class 12/16 discussion on why
 * TenantRepository must never go through TenantRoutingDataSource (avoids
 * infinite-recursion on cold-cache tenant resolution).
 */

@Configuration
@RequiredArgsConstructor
@EnableJpaRepositories(basePackages = PersistenceConstants.CONTROL_PLANE_PACKAGE, entityManagerFactoryRef = "masterEntityManagerFactory", transactionManagerRef = "masterTransactionManager")
@EntityScan(basePackages = PersistenceConstants.CONTROL_PLANE_PACKAGE)
public class MasterPersistenceConfig {

    private final PersistenceUnitBuilder persistenceUnitBuilder;

    @Bean
    @Primary
    public DataSource masterDataSource(
            final DataSourceProperties properties) {

        return properties
                .initializeDataSourceBuilder()
                .build();
    }

    @Bean("masterEntityManagerFactory")
    @Primary
    public LocalContainerEntityManagerFactoryBean masterEntityManagerFactory(
            final EntityManagerFactoryBuilder builder,
            final DataSource masterDataSource) {

        return persistenceUnitBuilder.buildEntityManagerFactory(
                builder,
                masterDataSource,
                PersistenceConstants.MASTER_PERSISTENCE_UNIT,
                PersistenceConstants.CONTROL_PLANE_PACKAGE,
                Map.of());
    }

    @Bean("masterTransactionManager")
    @Primary
    public PlatformTransactionManager masterTransactionManager(
            final LocalContainerEntityManagerFactoryBean masterEntityManagerFactory) {

        return persistenceUnitBuilder.buildTransactionManager(
                masterEntityManagerFactory);
    }
}