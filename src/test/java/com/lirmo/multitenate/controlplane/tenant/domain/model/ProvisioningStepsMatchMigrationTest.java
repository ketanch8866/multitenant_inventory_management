package com.lirmo.multitenate.controlplane.tenant.domain.model;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The steps the code knows and the steps the database accepts must be the same list, or a step would fail only at runtime. */
class ProvisioningStepsMatchMigrationTest {

  private static final Pattern CHECK = Pattern.compile("provisioning_step IN \\(([^)]*)\\)");

  @Test
  void theDatabaseAcceptsExactlyTheStepsTheCodeHas() throws IOException {
    final String sql = Files.readString(
        Path.of("src/main/resources/db/migration/master/V9__tenant_provisioning.sql"), StandardCharsets.UTF_8);
    final Matcher check = CHECK.matcher(sql);
    assertTrue(check.find(), "V9 must constrain provisioning_step");

    final Set<String> inTheDatabase = Arrays.stream(check.group(1).split(","))
        .map(name -> name.trim().replace("'", ""))
        .collect(Collectors.toCollection(TreeSet::new));
    final Set<String> inTheCode = Arrays.stream(ProvisioningStep.values())
        .map(Enum::name)
        .collect(Collectors.toCollection(TreeSet::new));

    assertEquals(inTheCode, inTheDatabase);
  }
}
