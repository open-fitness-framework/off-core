package org.openfitnessframework.off.core.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.eval.DecisionFixtures.*;
import static org.openfitnessframework.off.core.eval.EvalFixtures.*;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.AcceptedTraceEntry;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.DecisionResult;
import org.openfitnessframework.off.core.model.EvaluationStatus;
import org.openfitnessframework.off.core.model.ExcludedTraceEntry;
import org.openfitnessframework.off.core.model.Extensions;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.model.PredicateResult;
import org.openfitnessframework.off.core.model.RequirementOutcome;
import org.openfitnessframework.off.core.model.RequirementResult;

/**
 * The 25 core cases of §15.1 as decisions (AC-29). Unless stated otherwise each case has one
 * requirement, the A.3 policy (test key) and trusted signed evidence.
 */
class DecisionSection15Test {

  static final String A = "https://validator.example/reports/a.jwt";
  static final String B = "https://validator.example/reports/b.jwt";
  static final String RA = "https://validator.example/reports/ra";
  static final String RB = "https://validator.example/reports/rb";
  static final String HEIGHT = "height-completeness";

  /** One requirement: height-completeness gte 0.98. */
  private static Case measurementCase() {
    return decisionCase().profile(completenessOnly());
  }

  /** One requirement: schema eq true. */
  private static Case testCase() {
    return decisionCase().profile(without(profileTree(), "/requirements/1"));
  }

  private static RequirementResult only(FitnessDecision d) {
    assertThat(d.requirementResults()).hasSize(1);
    return d.requirementResults().getFirst();
  }

  private static void assertUnknown(FitnessDecision d, String... reasons) {
    RequirementResult r = only(d);
    assertThat(r.outcome()).isEqualTo(RequirementOutcome.UNKNOWN);
    assertThat(r.reasons()).containsExactly(reasons);
    assertThat(r.acceptedTrace()).isEmpty();
    assertThat(d.result()).isEqualTo(DecisionResult.NOT_ASSESSABLE);
  }

  private static void assertEvaluationError(FitnessDecision d, String code) {
    assertThat(d.evaluationStatus()).isEqualTo(EvaluationStatus.ERROR);
    assertThat(d.result()).isNull();
    assertThat(d.requirementResults()).isEmpty();
    assertThat(d.errors()).extracting(e -> e.code()).contains(code);
  }

  @Test
  @DisplayName("§15.1 Core: No matching report → requirement UNKNOWN; NOT_ASSESSABLE")
  void noMatchingReport() {
    Case c = measurementCase();
    c.report(A, sign(testOnly(RA, "{\"outcome\": \"earl:passed\"}")));
    FitnessDecision d = decide(c);
    assertUnknown(d, "NO_ADMISSIBLE_EVIDENCE");
    assertThat(only(d).excludedTrace()).isEmpty();
  }

  @Test
  @DisplayName("§15.1 Core: Admitted value 0.987 with minimum 0.98 → PASS; FIT")
  void value0987Minimum098() {
    Case c = measurementCase();
    c.report(A, sign(measurementOnly(RA, "0.987")));
    FitnessDecision d = decide(c);
    assertThat(only(d).outcome()).isEqualTo(RequirementOutcome.PASS);
    assertThat(d.result()).isEqualTo(DecisionResult.FIT);
  }

  @Test
  @DisplayName("§15.1 Core: Admitted value 0.987 with minimum 0.995 → FAIL; NOT_FIT")
  void value0987Minimum0995() {
    Case c =
        decisionCase()
            .profile(
                with(completenessOnly(), "/requirements/0/condition/expected/value", "\"0.995\""));
    c.report(A, sign(measurementOnly(RA, "0.987")));
    FitnessDecision d = decide(c);
    assertThat(only(d).outcome()).isEqualTo(RequirementOutcome.FAIL);
    assertThat(d.result()).isEqualTo(DecisionResult.NOT_FIT);
  }

  @Test
  @DisplayName("§15.1 Core: Value 0.979999 displayed as 98 percent → FAIL against gte 0.98")
  void value0979999() {
    Case c = measurementCase();
    c.report(A, sign(measurementOnly(RA, "0.979999")));
    FitnessDecision d = decide(c);
    assertThat(only(d).outcome()).isEqualTo(RequirementOutcome.FAIL);
    assertThat(only(d).acceptedTrace())
        .containsExactly(new AcceptedTraceEntry(RA, "heightCompleteness", PredicateResult.FAIL));
  }

  @Test
  @DisplayName("§15.1 Core: Validator crash → UNKNOWN with EXECUTION_ERROR")
  void validatorCrash() {
    Case c = testCase();
    c.report(
        A, sign(testOnly(RA, "{\"outcome\": \"earl:cantTell\", \"reason\": \"EXECUTION_ERROR\"}")));
    FitnessDecision d = decide(c);
    assertUnknown(d, "NO_ADMISSIBLE_EVIDENCE", "EXECUTION_ERROR");
    assertThat(only(d).excludedTrace())
        .containsExactly(new ExcludedTraceEntry(RA, "conformity", List.of("EXECUTION_ERROR")));
  }

  @Test
  @DisplayName(
      "§15.1 Core: Old snapshot or different representation → exclude with SUBJECT_MISMATCH")
  void oldSnapshotOrRepresentation() {
    Case c =
        measurementCase()
            .request(r ->
                with(
                    r,
                    "/subject/representationId",
                    "\"https://data.city.example/buildings/shapefile\""));
    c.report(A, sign(measurementOnly(RA, "0.99")));
    FitnessDecision d = decide(c);
    assertUnknown(d, "NO_ADMISSIBLE_EVIDENCE");
    assertThat(only(d).excludedTrace())
        .containsExactly(new ExcludedTraceEntry(RA, null, List.of("SUBJECT_MISMATCH")));
  }

  @Test
  @DisplayName("§15.1 Core: Schema version differs → no implicit schema compatibility; exclude")
  void schemaVersionDiffers() {
    Case c = testCase();
    c.report(
        A,
        sign(
            with(
                testOnly(RA, "{\"outcome\": \"earl:passed\"}"),
                "/credentialSubject/offReport/assertions/0/parameters/schema/id",
                "\"https://schemas.example.org/buildings/2.2\"")));
    FitnessDecision d = decide(c);
    assertUnknown(d, "NO_ADMISSIBLE_EVIDENCE");
    assertThat(only(d).excludedTrace())
        .containsExactly(new ExcludedTraceEntry(RA, "conformity", List.of("PARAMETERS_MISMATCH")));
  }

  @Test
  @DisplayName(
      "§15.1 Core: Same definition, different parameters → PARAMETERS_MISMATCH; no conflict")
  void sameDefinitionDifferentParameters() {
    Case c = measurementCase();
    c.report(A, sign(measurementOnly(RA, "0.99")));
    c.report(
        B,
        sign(
            with(
                measurementOnly(RB, "0.1"),
                "/credentialSubject/offReport/assertions/0/parameters/attribute",
                "\"width\"")));
    FitnessDecision d = decide(c);
    assertThat(only(d).outcome()).isEqualTo(RequirementOutcome.PASS);
    assertThat(only(d).excludedTrace())
        .containsExactly(
            new ExcludedTraceEntry(RB, "heightCompleteness", List.of("PARAMETERS_MISMATCH")));
    assertThat(d.result()).isEqualTo(DecisionResult.FIT);
  }

  @Test
  @DisplayName("§15.1 Core: Valid trusted pass and valid trusted fail → CONFLICT; NOT_ASSESSABLE")
  void passAndFail() {
    Case c = measurementCase();
    c.report(A, sign(measurementOnly(RA, "0.99")));
    c.report(B, sign(measurementOnly(RB, "0.95")));
    FitnessDecision d = decide(c);
    assertThat(only(d).outcome()).isEqualTo(RequirementOutcome.CONFLICT);
    assertThat(only(d).reasons()).containsExactly("CONFLICTING_EVIDENCE");
    assertThat(d.result()).isEqualTo(DecisionResult.NOT_ASSESSABLE);
  }

  @Test
  @DisplayName(
      "§15.1 Core: Valid trusted pass and invalidly signed fail → PASS; record rejection of the"
          + " invalid report")
  void passAndInvalidlySignedFail() {
    Case c = measurementCase();
    c.report(A, sign(measurementOnly(RA, "0.99")));
    c.report(B, sign(jcs(measurementOnly(RB, "0.95")), KID, 2));
    FitnessDecision d = decide(c);
    assertThat(only(d).outcome()).isEqualTo(RequirementOutcome.PASS);
    assertThat(only(d).excludedTrace())
        .containsExactly(new ExcludedTraceEntry(B, null, List.of("INVALID_SIGNATURE")));
    assertThat(d.result()).isEqualTo(DecisionResult.FIT);
  }

  @Test
  @DisplayName("§15.1 Core: Only an untrusted issuer reports pass → UNKNOWN")
  void onlyUntrustedIssuer() {
    Case c = measurementCase();
    JsonValue other = with(measurementOnly(RA, "0.99"), "/issuer", "\"" + OTHER_ISSUER + "\"");
    c.report(A, sign(jcs(other), OTHER_ISSUER + "#key-1", 2));
    FitnessDecision d = decide(c);
    assertUnknown(d, "NO_ADMISSIBLE_EVIDENCE");
    assertThat(only(d).excludedTrace())
        .containsExactly(new ExcludedTraceEntry(A, null, List.of("UNTRUSTED_ISSUER")));
  }

  @Test
  @DisplayName(
      "§15.1 Core: Old assessment reissued today → age applies to the assessment end; stale")
  void oldAssessmentReissued() {
    Case c = measurementCase();
    JsonValue r = measurementOnly(RA, "0.99");
    r = with(r, "/validFrom", "\"2026-11-28T00:00:00Z\"");
    r = with(r, "/credentialSubject/offReport/issuedAt", "\"2026-11-28T00:00:00Z\"");
    r = with(r, "/credentialSubject/offReport/assessment/endedAt", "\"2024-11-01T00:00:00Z\"");
    c.report(A, sign(r));
    FitnessDecision d = decide(c);
    assertUnknown(d, "NO_ADMISSIBLE_EVIDENCE");
    assertThat(only(d).excludedTrace())
        .containsExactly(
            new ExcludedTraceEntry(RA, "heightCompleteness", List.of("STALE_ASSESSMENT")));
  }

  @Test
  @DisplayName(
      "§15.1 Core: Supplementary evidence inaccessible under summary policy → no automatic"
          + " rejection")
  void inaccessibleEvidence() {
    Case c = measurementCase(); // the evidence log is not in the resolver
    c.report(A, sign(measurementOnly(RA, "0.99")));
    FitnessDecision d = decide(c);
    assertThat(only(d).outcome()).isEqualTo(RequirementOutcome.PASS);
    assertThat(only(d).excludedTrace()).isEmpty();
  }

  @Test
  @DisplayName("§15.1 Core: evaluatedAt equals validUntil → exclude as EXPIRED")
  void evaluatedAtEqualsValidUntil() {
    Instant validUntil = Instant.parse("2027-11-02T10:00:00Z");
    Case c = measurementCase().request(r -> with(r, "/evaluatedAt", "\"2027-11-02T10:00:00Z\""));
    c.report(A, sign(measurementOnly(RA, "0.99")));
    FitnessDecision d = decide(c, validUntil);
    assertUnknown(d, "NO_ADMISSIBLE_EVIDENCE");
    assertThat(only(d).excludedTrace())
        .containsExactly(new ExcludedTraceEntry(RA, null, List.of("EXPIRED")));
  }

  @Test
  @DisplayName("§15.1 Core: Age equals the allowed maximum → freshness passes")
  void ageEqualsMaximum() {
    Case c = measurementCase(); // maxAssessmentAgeSeconds 31536000 = 365 days
    c.report(
        A,
        sign(
            with(
                measurementOnly(RA, "0.99"),
                "/credentialSubject/offReport/assessment/endedAt",
                "\"2025-11-28T12:00:00Z\"")));
    FitnessDecision d = decide(c);
    assertThat(only(d).outcome()).isEqualTo(RequirementOutcome.PASS);
    assertThat(d.result()).isEqualTo(DecisionResult.FIT);
  }

  @Test
  @DisplayName("§15.1 Core: Mandatory set contains FAIL and UNKNOWN → NOT_FIT")
  void failAndUnknown() {
    Case c = decisionCase();
    c.report(A, sign(testOnly(RA, "{\"outcome\": \"earl:failed\"}")));
    FitnessDecision d = decide(c);
    assertThat(result(d, "schema").outcome()).isEqualTo(RequirementOutcome.FAIL);
    assertThat(result(d, HEIGHT).outcome()).isEqualTo(RequirementOutcome.UNKNOWN);
    assertThat(d.result()).isEqualTo(DecisionResult.NOT_FIT);
  }

  @Test
  @DisplayName("§15.1 Core: Reordered or identical duplicated reports → same semantic outcome")
  void reorderedOrDuplicated() {
    Case c = decisionCase();
    ArtifactRef a = c.report(A, sign(measurementOnly(RA, "0.99")));
    ArtifactRef b = c.report(B, sign(testOnly(RB, "{\"outcome\": \"earl:passed\"}")));
    List<RequirementResult> expected = decide(c).requirementResults();
    c.reports.clear();
    c.reports.addAll(List.of(b, a, b, a));
    FitnessDecision d = decide(c);
    assertThat(d.requirementResults()).isEqualTo(expected);
    assertThat(d.result()).isEqualTo(DecisionResult.FIT);
    assertThat(d.limitations()).hasSize(4);
  }

  @Test
  @DisplayName(
      "§15.1 Core: Same issuer and id with different authenticated payloads → quarantine"
          + " variants; REPORT_ID_EQUIVOCATION")
  void equivocation() {
    Case c = measurementCase();
    c.report(A, sign(measurementOnly(RA, "0.99")));
    c.report(B, sign(measurementOnly(RA, "0.5")));
    FitnessDecision d = decide(c);
    assertUnknown(d, "NO_ADMISSIBLE_EVIDENCE");
    ExcludedTraceEntry entry = new ExcludedTraceEntry(RA, null, List.of("REPORT_ID_EQUIVOCATION"));
    assertThat(only(d).excludedTrace()).containsExactly(entry, entry);
  }

  @Test
  @DisplayName("§15.1 Core: Unsupported assertion definition → UNKNOWN; UNSUPPORTED_DEFINITION")
  void unsupportedDefinition() {
    Case c = measurementCase();
    c.definitions = supported(conformityEntry());
    c.report(A, sign(measurementOnly(RA, "0.99")));
    FitnessDecision d = decide(c);
    assertUnknown(d, "UNSUPPORTED_DEFINITION");
  }

  @Test
  @DisplayName("§15.1 Core: Operator invalid for the condition's value type → evaluation error")
  void invalidOperator() {
    Case c =
        testCase()
            .profile(
                with(
                    without(profileTree(), "/requirements/1"),
                    "/requirements/0/condition/operator",
                    "\"gte\""));
    c.report(A, sign(testOnly(RA, "{\"outcome\": \"earl:passed\"}")));
    assertEvaluationError(decide(c), "INVALID_PROFILE");
  }

  @Test
  @DisplayName(
      "§15.1 Core: earl:inapplicable or earl:untested → UNKNOWN with distinct reason; no"
          + " automatic waiver or failure")
  void inapplicableOrUntested() {
    Case inapplicable = testCase();
    inapplicable.report(A, sign(testOnly(RA, "{\"outcome\": \"earl:inapplicable\"}")));
    assertUnknown(decide(inapplicable), "NO_ADMISSIBLE_EVIDENCE", "INAPPLICABLE");
    Case untested = testCase();
    untested.report(A, sign(testOnly(RA, "{\"outcome\": \"earl:untested\"}")));
    assertUnknown(decide(untested), "NO_ADMISSIBLE_EVIDENCE", "NOT_EXECUTED");
  }

  @Test
  @DisplayName(
      "§15.1 Core: Completed measurement without EARL outcome → value compared; success of"
          + " measurement is not a pass")
  void measurementWithoutOutcome() {
    Case c = measurementCase();
    c.report(A, sign(measurementOnly(RA, "0.5")));
    FitnessDecision d = decide(c);
    assertThat(only(d).outcome()).isEqualTo(RequirementOutcome.FAIL);
    assertThat(d.result()).isEqualTo(DecisionResult.NOT_FIT);
  }

  @Test
  @DisplayName(
      "§15.1 Core: Unsupported extension in profile or policy → evaluation error, result null;"
          + " UNSUPPORTED_EXTENSION")
  void unsupportedExtension() {
    Case profile =
        measurementCase()
            .profile(with(completenessOnly(), "/requiredExtensions", "[\"" + Extensions.E3 + "\"]"))
            .request(r -> with(r, "/requiredExtensions", "[\"" + Extensions.E3 + "\"]"));
    assertEvaluationError(decide(profile), "UNSUPPORTED_EXTENSION");
    Case policy =
        measurementCase()
            .policy(with(policyTree(), "/requiredExtensions", "[\"" + Extensions.E2 + "\"]"))
            .request(r -> with(r, "/requiredExtensions", "[\"" + Extensions.E2 + "\"]"));
    assertEvaluationError(decide(policy), "UNSUPPORTED_EXTENSION");
  }

  @Test
  @DisplayName(
      "§15.1 Core: Measurement execution failure → UNKNOWN; no zero-valued measurement is used")
  void measurementExecutionFailure() {
    Case c = measurementCase();
    c.report(
        A,
        sign(
            with(
                without(
                    measurementOnly(RA, "0"), "/credentialSubject/offReport/assertions/0/value"),
                "/credentialSubject/offReport/assertions/0/executionStatus",
                "\"error\"")));
    FitnessDecision d = decide(c);
    assertUnknown(d, "NO_ADMISSIBLE_EVIDENCE", "EXECUTION_ERROR");
    assertThat(only(d).excludedTrace())
        .containsExactly(
            new ExcludedTraceEntry(RA, "heightCompleteness", List.of("EXECUTION_ERROR")));
  }

  @Test
  @DisplayName(
      "§15.1 Core: Report names an earlier report in corrects → both evaluated on their own")
  void corrects() {
    Case c = measurementCase();
    c.report(A, sign(measurementOnly(RA, "0.95")));
    c.report(
        B,
        sign(
            with(
                measurementOnly(RB, "0.99"),
                "/credentialSubject/offReport/corrects",
                "\"" + RA + "\"")));
    FitnessDecision d = decide(c);
    assertThat(only(d).outcome()).isEqualTo(RequirementOutcome.CONFLICT);
    assertThat(only(d).acceptedTrace())
        .containsExactly(
            new AcceptedTraceEntry(RA, "heightCompleteness", PredicateResult.FAIL),
            new AcceptedTraceEntry(RB, "heightCompleteness", PredicateResult.PASS));
  }
}
