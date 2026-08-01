package com.lirmo.multitenate.configuration.persistence;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.jpa.EntityManagerFactoryBuilder;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.util.Map;
import java.util.Objects;
@Component
@RequiredArgsConstructor
public class PersistenceUnitBuilder {

  public LocalContainerEntityManagerFactoryBean buildEntityManagerFactory(
      final EntityManagerFactoryBuilder builder,
      final DataSource dataSource,
      final String persistenceUnit,
      final String packageToScan, Map<String, Object> jpaProperties) {

    return builder
        .dataSource(dataSource)
        .packages(packageToScan)
        .persistenceUnit(persistenceUnit)
        .properties(jpaProperties)
        .build();
  }

  public PlatformTransactionManager buildTransactionManager(
      final LocalContainerEntityManagerFactoryBean entityManagerFactory) {

    return new JpaTransactionManager(
        Objects.requireNonNull(
            entityManagerFactory.getObject(),
            "EntityManagerFactory must not be null"));
  }
}