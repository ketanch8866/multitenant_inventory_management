package com.lirmo.multitenate.migrations;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Expand, migrate, contract: while old and new code run side by side, a migration must not take away anything the
 * old code still uses. A migration that does contract the schema (drop, rename, retype, tighten, delete) is allowed,
 * but only when it says so with a "-- contract:" comment, which makes it a decision somebody wrote down, not an accident.
 */
class MigrationLintTest {

  private static final Path MIGRATIONS = Path.of("src", "main", "resources", "db", "migration");
  private static final String MARKER = "-- contract:";
  private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.DOTALL;
  private static final List<Pattern> CONTRACTING = List.of(
      Pattern.compile("\\bDROP\\s+(TABLE|COLUMN|CONSTRAINT|INDEX|TYPE|SCHEMA|VIEW)\\b", FLAGS),
      Pattern.compile("\\bRENAME\\b", FLAGS),
      Pattern.compile("\\bALTER\\s+COLUMN\\b[^;]*\\b(TYPE|SET\\s+NOT\\s+NULL)\\b", FLAGS),
      Pattern.compile("\\bTRUNCATE\\b", FLAGS),
      Pattern.compile("\\bDELETE\\s+FROM\\b", FLAGS));

  @Test
  void theLintReallyLooksAtTheMigrations() throws IOException {
    try (Stream<Path> files = Files.walk(MIGRATIONS)) {
      final long found = files.filter(file -> file.toString().endsWith(".sql")).count();

      assertTrue(found >= 6, "only " + found + " migrations found under " + MIGRATIONS.toAbsolutePath());
    }
  }

  @Test
  void noMigrationContractsTheSchemaWithoutSayingSo() throws IOException {
    try (Stream<Path> files = Files.walk(MIGRATIONS)) {
      final List<String> offenders = files
          .filter(file -> file.toString().endsWith(".sql"))
          .filter(file -> contractsWithoutMarker(read(file)))
          .map(file -> MIGRATIONS.relativize(file).toString())
          .sorted()
          .toList();

      assertTrue(offenders.isEmpty(),
          "these migrations drop, rename, retype or delete without a '-- contract: <why>' comment: " + offenders);
    }
  }

  @Test
  void theLintRecognisesEveryWayOfContractingTheSchema() {
    for (final String sql : List.of(
        "DROP TABLE categories;",
        "alter table products drop column price;",
        "ALTER TABLE products RENAME COLUMN name TO title;",
        "ALTER TABLE products RENAME TO items;",
        "ALTER TABLE products ALTER COLUMN price TYPE numeric(19,4);",
        "ALTER TABLE products\n    ALTER COLUMN name SET NOT NULL;",
        "TRUNCATE stock_movements;",
        "DELETE FROM products WHERE deleted;",
        "DROP INDEX idx_products_category;")) {
      assertTrue(contractsWithoutMarker(sql), "should be flagged: " + sql);
    }
  }

  @Test
  void theLintLeavesExpandingStatementsAndMarkedContractionsAlone() {
    for (final String sql : List.of(
        "CREATE TABLE stock_levels (product_id VARCHAR(36) NOT NULL);",
        "ALTER TABLE products ADD COLUMN barcode VARCHAR(64);",
        "CREATE INDEX idx_x ON products (name);",
        "INSERT INTO stock_levels SELECT product_id, 0 FROM products;",
        "ALTER TABLE products ALTER COLUMN name DROP NOT NULL;",
        "COMMENT ON TABLE products IS 'Product catalog';",
        "-- we never DROP TABLE here\nCREATE TABLE t (id INT);",
        "-- contract: nothing reads the old column since release 14\nALTER TABLE products DROP COLUMN legacy_ref;")) {
      assertFalse(contractsWithoutMarker(sql), "should be left alone: " + sql);
    }
  }

  private static boolean contractsWithoutMarker(final String sql) {
    if (sql.toLowerCase().contains(MARKER)) {
      return false;
    }
    final String code = sql.replaceAll("--[^\\n]*", "");
    return CONTRACTING.stream().anyMatch(pattern -> pattern.matcher(code).find());
  }

  private static String read(final Path file) {
    try {
      return Files.readString(file);
    } catch (final IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
