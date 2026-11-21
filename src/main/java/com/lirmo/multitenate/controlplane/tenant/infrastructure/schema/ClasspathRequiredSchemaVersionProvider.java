package com.lirmo.multitenate.controlplane.tenant.infrastructure.schema;

import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaVersion;
import com.lirmo.multitenate.controlplane.tenant.domain.port.out.RequiredSchemaVersionProvider;
import jakarta.annotation.PostConstruct;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "What the running code needs" is the newest tenant migration it ships. Read from the migration file names on the
 * classpath, so it needs no database and cannot drift from the migrations themselves.
 */
@Component
public class ClasspathRequiredSchemaVersionProvider implements RequiredSchemaVersionProvider {

  private static final String CLASSPATH_PREFIX = "classpath:";
  private static final Pattern MIGRATION_FILE = Pattern.compile("^V(\\d+(?:[._]\\d+)*)__.+\\.sql$");

  private final List<String> locations;
  private volatile SchemaVersion required;

  public ClasspathRequiredSchemaVersionProvider(final TenantSchemaProperties properties) {
    this.locations = List.copyOf(properties.locations());
  }

  /** Fail at startup, not on the first request, if the migrations cannot be found. */
  @PostConstruct
  void verifyMigrationsAreVisible() {
    required();
  }

  @Override
  public SchemaVersion required() {
    SchemaVersion known = this.required;
    if (known == null) {
      known = scan();
      this.required = known;
    }
    return known;
  }

  static Optional<SchemaVersion> versionOf(final String fileName) {
    if (fileName == null) {
      return Optional.empty();
    }
    final Matcher matcher = MIGRATION_FILE.matcher(fileName);
    return matcher.matches() ? Optional.of(SchemaVersion.of(matcher.group(1).replace('_', '.'))) : Optional.empty();
  }

  static Optional<SchemaVersion> highestOf(final Collection<String> fileNames) {
    return fileNames.stream()
        .map(ClasspathRequiredSchemaVersionProvider::versionOf)
        .flatMap(Optional::stream)
        .max(SchemaVersion::compareTo);
  }

  static String patternFor(final String location) {
    if (!location.startsWith(CLASSPATH_PREFIX)) {
      throw new IllegalArgumentException("Only classpath: migration locations are supported, got: " + location);
    }
    final String folder = location.substring(CLASSPATH_PREFIX.length()).replaceAll("/+$", "");
    return "classpath*:" + folder + "/V*__*.sql";
  }

  private SchemaVersion scan() {
    final PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
    final List<String> fileNames = new java.util.ArrayList<>();
    for (final String location : this.locations) {
      try {
        for (final Resource resource : resolver.getResources(patternFor(location))) {
          fileNames.add(resource.getFilename());
        }
      } catch (final IOException e) {
        throw new UncheckedIOException("Could not list the tenant migrations in " + location, e);
      }
    }
    return highestOf(fileNames).orElseThrow(
        () -> new IllegalStateException("No tenant migrations found in " + this.locations));
  }
}
