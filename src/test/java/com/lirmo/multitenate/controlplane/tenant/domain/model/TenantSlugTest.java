package com.lirmo.multitenate.controlplane.tenant.domain.model;

import com.lirmo.multitenate.controlplane.tenant.domain.exception.TenantDomainException;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TenantSlugTest {

  private static final String KEY = "0123456789abcdef0123456789abcdef";

  @Test
  void aLatinNameBecomesLowercaseWordsJoinedByHyphens() {
    assertEquals("acme-trading-co", TenantSlug.fromNameOrKey("  Acme  Trading, Co.  ", KEY).getValue());
  }

  @Test
  void aNameOfExactlyTheMinimumLengthIsKept() {
    assertEquals("abc", TenantSlug.fromNameOrKey("abc", KEY).getValue());
  }

  @Test
  void aNameInAnotherScriptFallsBackToTheKey() {
    assertEquals("tenant-01234567", TenantSlug.fromNameOrKey("ટેસ્ટ કંપની", KEY).getValue());
  }

  @Test
  void aNameWithTooLittleLeftFallsBackToTheKeyToo() {
    assertEquals("tenant-01234567", TenantSlug.fromNameOrKey("A!", KEY).getValue());
  }

  @Test
  void aVeryLongNameIsCutToTheLimitWithoutALoosePieceOfHyphen() {
    final String slug = TenantSlug.fromNameOrKey("word ".repeat(30), KEY).getValue();

    assertTrue(slug.length() <= 55, slug);
    assertFalse(slug.endsWith("-"), slug);
  }

  @Test
  void theSlugDoesNotDependOnTheLanguageOfTheMachine() {
    final Locale before = Locale.getDefault();
    try {
      Locale.setDefault(Locale.forLanguageTag("tr-TR"));

      assertEquals("title-company", TenantSlug.fromNameOrKey("TITLE Company", KEY).getValue());
    } finally {
      Locale.setDefault(before);
    }
  }

  @Test
  void aSuffixMakesItUnique() {
    assertEquals("acme-abc123", TenantSlug.ofRaw("acme").withSuffix("abc123").getValue());
  }

  @Test
  void aSuffixShortensALongSlugToStayWithinTheLimit() {
    final String slug = TenantSlug.ofRaw("a".repeat(55)).withSuffix("abc123").getValue();

    assertEquals(55, slug.length());
    assertTrue(slug.endsWith("-abc123"), slug);
  }

  @Test
  void aSlugThatBreaksTheRulesIsRefusedWithTheRealLimits() {
    final TenantDomainException refused = assertThrows(TenantDomainException.class, () -> TenantSlug.ofRaw("A!"));

    assertTrue(refused.getMessage().contains("3-55"), refused.getMessage());
  }
}
