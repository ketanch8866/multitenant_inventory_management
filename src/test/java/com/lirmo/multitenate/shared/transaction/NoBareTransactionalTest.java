package com.lirmo.multitenate.shared.transaction;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The rule "only {@code @TenantTransactional} and {@code @ControlPlaneTransactional}" as a test that reads the main
 * sources, so it needs no extra dependency. It is replaced by an ArchUnit rule once the test harness (P1-1) is in.
 */
class NoBareTransactionalTest {

  private static final Path MAIN_SOURCES = Path.of("src", "main", "java");
  private static final Set<String> THE_TWO_ANNOTATIONS = Set.of("TenantTransactional.java", "ControlPlaneTransactional.java");
  private static final List<String> FORBIDDEN = List.of(
      "org.springframework.transaction.annotation.Transactional",
      "org.springframework.transaction.annotation.*",
      "jakarta.transaction.Transactional",
      "jakarta.transaction.*",
      "javax.transaction.Transactional",
      "javax.transaction.*");

  @Test
  void theScanReallyLooksAtTheSources() throws IOException {
    try (Stream<Path> files = Files.walk(MAIN_SOURCES)) {
      final long scanned = files.filter(file -> file.toString().endsWith(".java")).count();

      assertTrue(scanned > 50, "only " + scanned + " source files found under " + MAIN_SOURCES.toAbsolutePath());
    }
  }

  @Test
  void noClassDeclaresATransactionWithoutSayingWhichDatabase() throws IOException {
    try (Stream<Path> files = Files.walk(MAIN_SOURCES)) {
      final List<String> offenders = files
          .filter(file -> file.toString().endsWith(".java"))
          .filter(file -> !THE_TWO_ANNOTATIONS.contains(file.getFileName().toString()))
          .filter(file -> declaresForbidden(read(file)))
          .map(file -> MAIN_SOURCES.relativize(file).toString())
          .sorted()
          .toList();

      assertTrue(offenders.isEmpty(),
          "use @TenantTransactional or @ControlPlaneTransactional instead of @Transactional in: " + offenders);
    }
  }

  @Test
  void theScanRecognisesEveryWayOfPullingInATransactionalAnnotation() {
    assertTrue(declaresForbidden("import org.springframework.transaction.annotation.Transactional;"));
    assertTrue(declaresForbidden("import org.springframework.transaction.annotation.*;"));
    assertTrue(declaresForbidden("@org.springframework.transaction.annotation.Transactional"));
    assertTrue(declaresForbidden("import jakarta.transaction.Transactional;"));
    assertTrue(declaresForbidden("import jakarta.transaction.*;"));
  }

  @Test
  void theScanLeavesTheTwoAllowedAnnotationsAndUnrelatedTransactionTypesAlone() {
    assertFalse(declaresForbidden("import com.lirmo.multitenate.shared.transaction.TenantTransactional;"));
    assertFalse(declaresForbidden("import com.lirmo.multitenate.shared.transaction.ControlPlaneTransactional;"));
    assertFalse(declaresForbidden("import org.springframework.transaction.event.TransactionalEventListener;"));
    assertFalse(declaresForbidden("import org.springframework.transaction.PlatformTransactionManager;"));
  }

  private static boolean declaresForbidden(final String source) {
    return FORBIDDEN.stream().anyMatch(source::contains);
  }

  private static String read(final Path file) {
    try {
      return Files.readString(file);
    } catch (final IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
