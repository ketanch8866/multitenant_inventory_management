package com.lirmo.multitenate.controlplane.tenant.infrastructure.template;

import com.lirmo.multitenate.testsupport.PostgresTestSupport;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Plain JDBC against the test server the way a person with psql would look at it, so the tests check what is really
 * in PostgreSQL and not what the code under test says about it.
 */
final class TemplateTestDatabases {

  private TemplateTestDatabases() {
  }

  static Connection connect(final String database) throws SQLException {
    return DriverManager.getConnection(
        PostgresTestSupport.urlOf(database), PostgresTestSupport.adminUsername(), PostgresTestSupport.adminPassword());
  }

  /** Runs a statement in the maintenance database. */
  static void run(final String sql) {
    runIn("postgres", sql);
  }

  static void runIn(final String database, final String sql) {
    try (Connection connection = connect(database); Statement statement = connection.createStatement()) {
      statement.execute(sql);
    } catch (final SQLException e) {
      throw new IllegalStateException(sql, e);
    }
  }

  /** The first column of the first row, as text. */
  static String scalar(final String database, final String sql) {
    try (Connection connection = connect(database);
         Statement statement = connection.createStatement();
         ResultSet rows = statement.executeQuery(sql)) {
      return rows.next() ? rows.getString(1) : null;
    } catch (final SQLException e) {
      throw new IllegalStateException(sql, e);
    }
  }

  /** The first column of the first row, as a boolean; PostgreSQL's text form of one is "t" or "f", not "true". */
  static boolean flag(final String database, final String sql) {
    try (Connection connection = connect(database);
         Statement statement = connection.createStatement();
         ResultSet rows = statement.executeQuery(sql)) {
      return rows.next() && rows.getBoolean(1);
    } catch (final SQLException e) {
      throw new IllegalStateException(sql, e);
    }
  }

  static boolean exists(final String database) {
    return flag("postgres", "SELECT EXISTS (SELECT 1 FROM pg_database WHERE datname = '" + database + "')");
  }

  static boolean isTemplate(final String database) {
    return flag("postgres",
        "SELECT EXISTS (SELECT 1 FROM pg_database WHERE datname = '" + database + "' AND datistemplate)");
  }

  static boolean allowsConnections(final String database) {
    return flag("postgres", "SELECT datallowconn FROM pg_database WHERE datname = '" + database + "'");
  }

  /** A database that only has the name and the flags of a template; enough for what chooses and retires them. */
  static void fakeTemplate(final String name) {
    run("CREATE DATABASE \"" + name + "\"");
    run("ALTER DATABASE \"" + name + "\" WITH IS_TEMPLATE true ALLOW_CONNECTIONS false");
  }

  /** Drops a database whether or not it is flagged as a template; a missing one is not an error. */
  static void drop(final String name) {
    if (isTemplate(name)) {
      run("ALTER DATABASE \"" + name + "\" WITH IS_TEMPLATE false");
    }
    run("DROP DATABASE IF EXISTS \"" + name + "\" WITH (FORCE)");
  }

  /** Every template and unfinished template build on the server, so one test never sees another's. */
  static void dropAllTemplates() {
    final List<String> names = new ArrayList<>();
    try (Connection connection = connect("postgres");
         Statement statement = connection.createStatement();
         ResultSet rows = statement.executeQuery("SELECT datname FROM pg_database WHERE datname LIKE 'tpl\\_tenant\\_v%'")) {
      while (rows.next()) {
        names.add(rows.getString(1));
      }
    } catch (final SQLException e) {
      throw new IllegalStateException(e);
    }
    names.forEach(TemplateTestDatabases::drop);
  }
}
