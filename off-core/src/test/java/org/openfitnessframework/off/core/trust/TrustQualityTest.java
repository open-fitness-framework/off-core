package org.openfitnessframework.off.core.trust;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.trust.TrustFixtures.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Codes, determinism and source checks of the trust package. */
class TrustQualityTest {

  static final Path TRUST = Path.of("src/main/java/org/openfitnessframework/off/core/trust");

  @Test
  @DisplayName("§11 AC-18: the reason codes are the specification's codes, unchanged")
  void specCodes() {
    assertThat(Arrays.stream(TrustReasonCode.values()).map(TrustReasonCode::specName))
        .containsExactly(
            "UNTRUSTED_ISSUER",
            "UNAUTHORIZED_DEFINITION",
            "METHOD_NOT_ALLOWED",
            "COVERAGE_NOT_ALLOWED",
            "STALE_ASSESSMENT",
            "INVALID_TIME");
    for (TrustReasonCode code : TrustReasonCode.values()) {
      assertThat(code.specName()).isEqualTo(code.name());
    }
  }

  @Test
  @DisplayName("§5.3 / §8.2 AC-20: no network, file system, clock or global mutable state in trust")
  void noNetworkFilesClockOrGlobalState() throws IOException {
    List<Path> sources;
    try (Stream<Path> files = Files.walk(TRUST)) {
      sources = files.filter(p -> p.toString().endsWith(".java")).toList();
    }
    assertThat(sources).hasSizeGreaterThan(6);
    for (Path p : sources) {
      String s = Files.readString(p, StandardCharsets.UTF_8);
      assertThat(s)
          .as(p.toString())
          .doesNotContain("java.net.")
          .doesNotContain("java.nio.file")
          .doesNotContain("java.io.")
          .doesNotContain("Instant.now")
          .doesNotContain("Clock")
          .doesNotContain("currentTimeMillis")
          .doesNotContain("nanoTime")
          .doesNotContain("Locale")
          .doesNotContain("String.format")
          .doesNotContainPattern("static (?!final)[A-Za-z<>\\[\\], ]+ [a-zA-Z_]+ *(=|;)");
    }
  }

  @Test
  @DisplayName("§5.3 / §8.2 AC-19: results are identical under any locale and time zone")
  void localeAndTimeZone() {
    Locale locale = Locale.getDefault();
    TimeZone zone = TimeZone.getDefault();
    try {
      String reference = run();
      for (String tag : List.of("tr-TR", "ar-EG", "th-TH-u-nu-thai", "de-DE")) {
        Locale.setDefault(Locale.forLanguageTag(tag));
        for (String tz : List.of("Pacific/Kiritimati", "America/St_Johns", "UTC")) {
          TimeZone.setDefault(TimeZone.getTimeZone(tz));
          assertThat(run()).as(tag + " " + tz).isEqualTo(reference);
        }
      }
    } finally {
      Locale.setDefault(locale);
      TimeZone.setDefault(zone);
    }
  }

  private static String run() {
    EffectiveConstraints c =
        TrustPolicies.effectiveConstraints(
            policy("\"allowedMethods\":[" + M2 + "],\"maxAssessmentAgeSeconds\":10"),
            requirement("{\"allowedIssuers\":[\"" + OTHER + "\"],\"allowedCoverage\":[]}"));
    return c
        + " "
        + c.unsatisfiableCauses()
        + " "
        + TrustPolicies.checkAdmission(c, a2(), record(a2(), 0), EVALUATED)
        + " "
        + TrustPolicies.checkAdmission(
            c, endedAt("2027-01-01T00:00:00Z"), record(a2(), 0), EVALUATED)
        + " "
        + TrustPolicies.authorizeDefinition(
            policy("", issuer(ISSUER, KID, X3, Y3, DEF_SCHEMA)), a2(), record(a2(), 1));
  }
}
