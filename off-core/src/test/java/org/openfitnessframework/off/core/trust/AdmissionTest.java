package org.openfitnessframework.off.core.trust;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openfitnessframework.off.core.trust.TrustFixtures.*;
import static org.openfitnessframework.off.core.trust.TrustReasonCode.*;

import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.FitnessReportCredential;

class AdmissionTest {

  static EffectiveConstraints constraints(String policyExtra, @Nullable String evidence) {
    return TrustPolicies.effectiveConstraints(policy(policyExtra), requirement(evidence));
  }

  static TrustCheck check(EffectiveConstraints c, FitnessReportCredential credential) {
    return TrustPolicies.checkAdmission(c, credential, record(credential, 0), EVALUATED);
  }

  @Test
  @DisplayName("§5.3 / §8.2 AC-9: a record meeting every constraint is admitted")
  void admitted() {
    TrustCheck result = check(constraints("\"maxAssessmentAgeSeconds\":63072000", "{}"), a2());
    assertThat(result.isPassed()).isTrue();
    assertThat(result.reasons()).isEmpty();
  }

  @Test
  @DisplayName("§5.3 AC-10: an issuer excluded by allowedIssuers is UNTRUSTED_ISSUER (profile)")
  void excludedByProfile() {
    EffectiveConstraints c =
        TrustPolicies.effectiveConstraints(
            policy("", a2Issuer(), issuer(OTHER, OTHER_KID, X1, Y1, DEF_SCHEMA)),
            requirement("{\"allowedIssuers\":[\"" + OTHER + "\"]}"));
    TrustCheck result = check(c, a2());
    assertThat(result.codes()).containsExactly(UNTRUSTED_ISSUER);
    assertThat(result.reasons().get(0).message())
        .contains(ISSUER)
        .contains("excluded by the profile");
  }

  @Test
  @DisplayName("§8.2 AC-10: an issuer the policy does not trust is UNTRUSTED_ISSUER (policy)")
  void notInPolicy() {
    TrustCheck result = check(constraints("", null), withIssuer("https://unknown.example/i"));
    assertThat(result.codes()).containsExactly(UNTRUSTED_ISSUER);
    assertThat(result.reasons().get(0).message()).contains("not a trusted issuer of the policy");
  }

  @Test
  @DisplayName("§5.3 / §8.2 AC-11: a method not in the effective methods is METHOD_NOT_ALLOWED")
  void methodNotAllowed() {
    EffectiveConstraints c = constraints("\"allowedMethods\":[" + M2 + "]", null);
    assertThat(check(c, a2()).codes()).containsExactly(METHOD_NOT_ALLOWED);
    assertThat(check(c, withMethod(M2)).isPassed()).isTrue();
    // exact ArtifactRef equality: same id, other digest is not allowed
    EffectiveConstraints exact = constraints("\"allowedMethods\":[" + M1_OTHER_DIGEST + "]", null);
    assertThat(check(exact, a2()).codes()).containsExactly(METHOD_NOT_ALLOWED);
  }

  @Test
  @DisplayName("§5.3 / §8.2 AC-11: with any method, no method check fails")
  void anyMethod() {
    EffectiveConstraints c = constraints("", null);
    assertThat(c.anyMethod()).isTrue();
    assertThat(check(c, withMethod(M2)).isPassed()).isTrue();
    assertThat(check(c, withMethod(M1_OTHER_DIGEST)).isPassed()).isTrue();
  }

  @Test
  @DisplayName(
      "§5.3 / §8.2 AC-12: a coverage kind not in the effective coverage is COVERAGE_NOT_ALLOWED")
  void coverageNotAllowed() {
    TrustCheck result = check(constraints("", "{\"allowedCoverage\":[]}"), a2());
    assertThat(result.codes()).containsExactly(COVERAGE_NOT_ALLOWED);
    assertThat(result.reasons().get(0).message()).contains("complete");
  }

  @Test
  @DisplayName("§5.3 / §8.2 AC-13 EC-6: age above the maximum is STALE_ASSESSMENT, equal admitted")
  void staleBoundary() {
    EffectiveConstraints c = constraints("", "{\"maxAssessmentAgeSeconds\":31536000}");
    // 2026-11-28T12:00:00Z minus 31536000 s = 2025-11-28T12:00:00Z
    assertThat(check(c, endedAt("2025-11-28T12:00:00Z")).isPassed()).isTrue();
    TrustCheck stale = check(c, endedAt("2025-11-28T11:59:59Z"));
    assertThat(stale.codes()).containsExactly(STALE_ASSESSMENT);
    assertThat(stale.reasons().get(0).message()).contains("31536001").contains("31536000");
  }

  @Test
  @DisplayName("§5.3 / §8.2 AC-13: without a maximum age no age check fails")
  void noMaxAge() {
    assertThat(check(constraints("", null), endedAt("2001-01-01T00:00:00Z")).isPassed()).isTrue();
  }

  @Test
  @DisplayName("§5.3 / §8.2 EC-5: maximum age 0 admits only an assessment ending at evaluatedAt")
  void maxAgeZero() {
    EffectiveConstraints c = constraints("\"maxAssessmentAgeSeconds\":0", null);
    assertThat(check(c, endedAt("2026-11-28T12:00:00Z")).isPassed()).isTrue();
    assertThat(check(c, endedAt("2026-11-28T11:59:59Z")).codes()).containsExactly(STALE_ASSESSMENT);
  }

  @Test
  @DisplayName(
      "§5.3 / §15.1 EC-7: age is measured from endedAt, not issuedAt (old assessment reissued)")
  void oldAssessmentReissued() {
    // A.2 is issued 2026-11-02; the assessment ended two years before evaluatedAt.
    EffectiveConstraints c = constraints("", "{\"maxAssessmentAgeSeconds\":31536000}");
    FitnessReportCredential reissued = endedAt("2024-11-28T12:00:00Z");
    assertThat(reissued.offReport().issuedAt()).isEqualTo(Instant.parse("2026-11-02T10:00:00Z"));
    assertThat(check(c, reissued).codes()).containsExactly(STALE_ASSESSMENT);
  }

  @Test
  @DisplayName(
      "§10.2 / §10.3 AC-14: endedAt after evaluatedAt is INVALID_TIME, not STALE_ASSESSMENT")
  void futureEndedAt() {
    EffectiveConstraints c = constraints("\"maxAssessmentAgeSeconds\":0", null);
    TrustCheck result = check(c, endedAt("2026-11-28T12:00:01Z"));
    assertThat(result.codes()).containsExactly(INVALID_TIME);
    assertThat(result.reasons().get(0).message())
        .contains("2026-11-28T12:00:01Z")
        .contains("2026-11-28T12:00:00Z");
    assertThat(check(constraints("", null), endedAt("2030-01-01T00:00:00Z")).codes())
        .containsExactly(INVALID_TIME);
  }

  @Test
  @DisplayName("§5.3 / §8.2 AC-15: all reasons in the order issuer, method, coverage, time")
  void allReasonsInOrder() {
    EffectiveConstraints c =
        TrustPolicies.effectiveConstraints(
            policy("\"allowedMethods\":[" + M2 + "],\"maxAssessmentAgeSeconds\":10"),
            requirement("{\"allowedCoverage\":[]}"));
    FitnessReportCredential report = credential(OTHER, M1, "2020-01-01T00:00:00Z");
    assertThat(check(c, report).codes())
        .containsExactly(
            UNTRUSTED_ISSUER, METHOD_NOT_ALLOWED, COVERAGE_NOT_ALLOWED, STALE_ASSESSMENT);
    assertThat(check(c, credential(OTHER, M1, "2027-01-01T00:00:00Z")).codes())
        .containsExactly(UNTRUSTED_ISSUER, METHOD_NOT_ALLOWED, COVERAGE_NOT_ALLOWED, INVALID_TIME);
    assertThat(check(c, withMethod(M1)).codes())
        .containsExactly(METHOD_NOT_ALLOWED, COVERAGE_NOT_ALLOWED, STALE_ASSESSMENT);
  }

  @Test
  @DisplayName("§5.3 AC-16: records with opposite results of one report get identical admission")
  void valuesNotLookedAt() {
    // A.2 record 0 is a passed test, record 1 a measurement; both get the same result.
    FitnessReportCredential report = withMethod(M2);
    EffectiveConstraints c = constraints("\"allowedMethods\":[" + M1 + "]", null);
    AssertionRecord passed = record(report, 0);
    AssertionRecord measurement = record(report, 1);
    assertThat(TrustPolicies.checkAdmission(c, report, passed, EVALUATED))
        .isEqualTo(TrustPolicies.checkAdmission(c, report, measurement, EVALUATED));
    EffectiveConstraints ok = constraints("", null);
    assertThat(TrustPolicies.checkAdmission(ok, a2(), record(a2(), 0), EVALUATED))
        .isEqualTo(TrustPolicies.checkAdmission(ok, a2(), record(a2(), 1), EVALUATED))
        .isEqualTo(TrustCheck.passed());
  }

  @Test
  @DisplayName("§5.3 EC-2 AC-17: unsatisfiable constraints still check each record individually")
  void unsatisfiableStillChecked() {
    EffectiveConstraints c =
        TrustPolicies.effectiveConstraints(
            policy("\"allowedMethods\":[" + M1 + "]"),
            requirement("{\"allowedMethods\":[" + M2 + "],\"maxAssessmentAgeSeconds\":10}"));
    assertThat(c.isUnsatisfiable()).isTrue();
    assertThat(check(c, a2()).codes()).containsExactly(METHOD_NOT_ALLOWED, STALE_ASSESSMENT);
    assertThat(check(c, endedAt("2026-11-28T11:59:55Z")).codes())
        .containsExactly(METHOD_NOT_ALLOWED);
    EffectiveConstraints noCoverage = constraints("", "{\"allowedCoverage\":[]}");
    assertThat(check(noCoverage, a2()).codes()).containsExactly(COVERAGE_NOT_ALLOWED);
    assertThat(check(noCoverage, withIssuer(OTHER)).codes())
        .containsExactly(UNTRUSTED_ISSUER, COVERAGE_NOT_ALLOWED);
  }

  @Test
  @DisplayName("§4.2 AC-19: evaluatedAt with a fraction of a second is a programming error")
  void fractionalEvaluatedAt() {
    EffectiveConstraints c = constraints("", null);
    FitnessReportCredential a2 = a2();
    assertThatThrownBy(() ->
            TrustPolicies.checkAdmission(
                c, a2, record(a2, 0), Instant.parse("2026-11-28T12:00:00.5Z")))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("whole seconds");
    assertThatThrownBy(() ->
            TrustPolicies.checkAdmission(
                c, a2, DefinitionAuthorizationTest.foreign(record(a2, 0)), EVALUATED))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
