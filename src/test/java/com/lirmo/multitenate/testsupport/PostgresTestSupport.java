package com.lirmo.multitenate.testsupport;

import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * One PostgreSQL container per test JVM, started on first use. Every caller gets its own empty database inside it,
 * so integration tests stay independent without paying for a container each. Needs a running Docker.
 */
public final class PostgresTestSupport {

  private static final int POSTGRES_PORT = 5432;
  private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");
  private static final AtomicInteger DATABASE_SEQUENCE = new AtomicInteger();

  static {
    POSTGRES.start();
  }

  private PostgresTestSupport() {
  }

  /**
   * Creates a new empty database and returns a connection-per-call DataSource for it.
   */
  public static DataSource newDatabase(final String purpose) {
    final String name = createDatabase(purpose);
    return new DriverManagerDataSource(urlOf(name), POSTGRES.getUsername(), POSTGRES.getPassword());
  }

  /**
   * Creates a new empty database and returns its name, for tests that connect with their own credentials.
   */
  public static String createDatabase(final String purpose) {
    if (!purpose.matches("[a-z]+")) {
      throw new IllegalArgumentException("purpose must be lowercase letters only: " + purpose);
    }
    final String name = "it_%s_%d".formatted(purpose, DATABASE_SEQUENCE.incrementAndGet());
    try (Connection connection = DriverManager.getConnection(
        urlOf("postgres"), POSTGRES.getUsername(), POSTGRES.getPassword());
         Statement statement = connection.createStatement()) {
      statement.execute("CREATE DATABASE " + name);
    } catch (final SQLException e) {
      throw new IllegalStateException("Could not create test database " + name, e);
    }
    return name;
  }

  public static String host() {
    return POSTGRES.getHost();
  }

  public static int port() {
    return POSTGRES.getMappedPort(POSTGRES_PORT);
  }

  public static String adminUsername() {
    return POSTGRES.getUsername();
  }

  public static String adminPassword() {
    return POSTGRES.getPassword();
  }

  public static String urlOf(final String database) {
    return "jdbc:postgresql://%s:%d/%s".formatted(host(), port(), database);
  }
}
