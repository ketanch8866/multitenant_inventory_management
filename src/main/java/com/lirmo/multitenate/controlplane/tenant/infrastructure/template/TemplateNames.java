package com.lirmo.multitenate.controlplane.tenant.infrastructure.template;

import com.lirmo.multitenate.controlplane.tenant.domain.model.SchemaVersion;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * What a template database is called, and the other way round. The prefix cannot be mistaken for a tenant database
 * ({@code tenant_} followed by 32 hex digits), so nothing that lists or cleans tenant databases ever meets a template.
 */
final class TemplateNames {

  private static final String PREFIX = "tpl_tenant_v";
  private static final String BUILD_SUFFIX = "_build";

  /** The same pattern as a PostgreSQL regular expression, for listing finished templates on a shard. */
  static final String READY_NAME_REGEX = "^tpl_tenant_v[0-9]+(_[0-9]+)*$";

  private static final Pattern READY = Pattern.compile(READY_NAME_REGEX);

  private TemplateNames() {
  }

  /** The name of the finished template of this schema version: {@code 2} gives {@code tpl_tenant_v2}. */
  static String ready(final SchemaVersion version) {
    return PREFIX + version.toString().replace('.', '_');
  }

  /** The name the template has while it is being built. It becomes {@link #ready} only when it is complete. */
  static String building(final SchemaVersion version) {
    return ready(version) + BUILD_SUFFIX;
  }

  /**
   * The schema version a finished template's name stands for, or empty if the name is not one of ours. Only the exact
   * name {@link #ready} gives counts, so a lookalike such as {@code tpl_tenant_v01} is never taken for a template.
   */
  static Optional<SchemaVersion> versionOf(final String dbName) {
    if (dbName == null || !READY.matcher(dbName).matches()) {
      return Optional.empty();
    }
    try {
      final SchemaVersion version = SchemaVersion.of(dbName.substring(PREFIX.length()).replace('_', '.'));
      return ready(version).equals(dbName) ? Optional.of(version) : Optional.empty();
    } catch (final IllegalArgumentException e) {
      return Optional.empty(); // more digits than a version part can hold
    }
  }
}
