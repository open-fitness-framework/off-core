package org.openfitnessframework.off.core.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openfitnessframework.off.core.ViolationCode.*;
import static org.openfitnessframework.off.core.model.Fixtures.a5;
import static org.openfitnessframework.off.core.model.Fixtures.assertViolations;
import static org.openfitnessframework.off.core.model.Fixtures.bytes;
import static org.openfitnessframework.off.core.model.Fixtures.get;
import static org.openfitnessframework.off.core.model.Fixtures.v;
import static org.openfitnessframework.off.core.model.Fixtures.with;
import static org.openfitnessframework.off.core.model.Fixtures.without;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonNull;
import org.openfitnessframework.off.core.json.JsonValue;

class FitnessDecisionTest {

  private static final String RR = "/requirementResults/0";
  private static final String ACC = RR + "/acceptedTrace/0";
  private static final String EXCLUDED =
      "{\"report\": \"https://validator.example/reports/2026-0041\", \"reasons\": [\"EXPIRED\"]}";

  private static void assertDecision(JsonValue decision, String... expected) {
    assertViolations(FitnessDecision.read(decision), expected);
  }

  /** EC-12: an evaluation error without requirement results. */
  private static JsonValue error() {
    JsonValue d = with(a5(), "/evaluationStatus", "\"error\"");
    d = with(d, "/result", "null");
    d = with(d, "/requirementResults", "[]");
    return with(
        d, "/errors", "[{\"code\": \"POLICY_UNAVAILABLE\", \"message\": \"Policy not found.\"}]");
  }

  @Test
  @DisplayName(
      "§11 / Appendix A.5 AC-40 AC-3: A.5 is valid and converts back to the identical tree")
  void appendixA5() {
    Validation<FitnessDecision> r = FitnessDecision.read(a5());
    assertThat(r.violations()).isEmpty();
    FitnessDecision d = r.value();
    assertThat(d.toJson()).isEqualTo(a5());
    assertThat(d.result()).isEqualTo(DecisionResult.FIT);
    assertThat(d.evaluationStatus()).isEqualTo(EvaluationStatus.COMPLETED);
    assertThat(d.requirementResults().get(1).acceptedTrace().get(0).predicate())
        .isEqualTo(PredicateResult.PASS);
    assertThat(FitnessDecision.read(bytes("/spec/a5-decision.json")).value()).isEqualTo(d);
  }

  @Test
  @DisplayName("§11 EC-12 AC-30: an evaluation error with result null round-trips")
  void errorDecision() {
    Validation<FitnessDecision> r = FitnessDecision.read(error());
    assertThat(r.violations()).isEmpty();
    assertThat(r.value().result()).isNull();
    assertThat(r.value().toJson()).isEqualTo(error());
    assertThat(r.value().toJson().members().get("result")).isEqualTo(JsonNull.INSTANCE);
  }

  @Test
  @DisplayName("§11 AC-2: builders and of() give the same objects and violations as reading")
  void builder() {
    FitnessDecision d = FitnessDecision.read(a5()).value();
    Validation<FitnessDecision> built =
        FitnessDecision.builder()
            .id(d.id())
            .request(d.request())
            .evaluator(d.evaluator())
            .decidedAt(d.decidedAt())
            .evaluationStatus(d.evaluationStatus())
            .result(d.result())
            .requirementResults(d.requirementResults())
            .errors(d.errors())
            .limitations(d.limitations())
            .build();
    assertThat(built.value()).isEqualTo(d);
    // result null is written as JSON null: a completed evaluation then mismatches
    assertViolations(
        FitnessDecision.builder()
            .id(d.id())
            .request(d.request())
            .evaluator(d.evaluator())
            .decidedAt(d.decidedAt())
            .evaluationStatus(EvaluationStatus.COMPLETED)
            .requirementResults(List.of())
            .errors(List.of())
            .limitations(List.of())
            .build(),
        v(DECISION_FORM_MISMATCH, "/result"));
    assertThatThrownBy(() ->
            new FitnessDecision(
                d.id(),
                d.request(),
                d.evaluator(),
                d.decidedAt(),
                EvaluationStatus.ERROR,
                DecisionResult.FIT,
                List.of(),
                List.of(),
                List.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(Evaluator.of(d.evaluator().id(), d.evaluator().version()).value())
        .isEqualTo(d.evaluator());
    assertThat(Evaluator.read(d.evaluator().toJson()).value()).isEqualTo(d.evaluator());
    RequirementResult rr = d.requirementResults().get(0);
    assertThat(
            RequirementResult.builder()
                .id(rr.id())
                .outcome(rr.outcome())
                .reasons(rr.reasons())
                .acceptedTrace(rr.acceptedTrace())
                .excludedTrace(rr.excludedTrace())
                .build()
                .value())
        .isEqualTo(rr);
    assertThat(RequirementResult.read(rr.toJson()).value()).isEqualTo(rr);
    AcceptedTraceEntry a = rr.acceptedTrace().get(0);
    assertThat(AcceptedTraceEntry.of(a.report(), a.assertion(), a.predicate()).value())
        .isEqualTo(a);
    assertThat(AcceptedTraceEntry.read(a.toJson()).value()).isEqualTo(a);
    ExcludedTraceEntry e =
        ExcludedTraceEntry.of("https://validator.example/reports/1", null, List.of("EXPIRED"))
            .value();
    assertThat(e.toJson().members()).containsOnlyKeys("report", "reasons");
    assertThat(ExcludedTraceEntry.read(e.toJson()).value()).isEqualTo(e);
    DecisionError err = DecisionError.of("INVALID_PROFILE", "Bad profile.").value();
    assertThat(DecisionError.read(err.toJson()).value()).isEqualTo(err);
    assertViolations(DecisionError.of("invalid", "x"), v(INVALID_REASON_CODE, "/code"));
    assertThat(
            FitnessDecision.builder()
                .id(d.id())
                .request(d.request())
                .evaluator(d.evaluator())
                .decidedAt(Instant.parse("2026-11-28T12:00:00Z"))
                .evaluationStatus(EvaluationStatus.ERROR)
                .result(null)
                .requirementResults(List.of())
                .errors(List.of(err))
                .limitations(List.of())
                .build()
                .isValid())
        .isTrue();
  }

  @Test
  @DisplayName("§11 AC-5 AC-30: header, identity, request, evaluator, time and status")
  void members() {
    assertDecision(with(a5(), "/type", "\"EvaluationRequest\""), v(INVALID_ENUM_VALUE, "/type"));
    assertDecision(with(a5(), "/id", "\"decisions/1\""), v(INVALID_URI, "/id"));
    assertDecision(without(a5(), "/request/digest"), v(MISSING_MEMBER, "/request"));
    assertDecision(
        with(a5(), "/evaluator/version", "\"\""), v(INVALID_VALUE, "/evaluator/version"));
    assertDecision(with(a5(), "/evaluator/id", "\"e\""), v(INVALID_URI, "/evaluator/id"));
    assertDecision(with(a5(), "/evaluator/name", "\"x\""), v(UNKNOWN_MEMBER, "/evaluator/name"));
    assertDecision(with(a5(), "/evaluator", "[]"), v(WRONG_JSON_TYPE, "/evaluator"));
    assertDecision(with(a5(), "/decidedAt", "\"2026-11-28\""), v(INVALID_TIMESTAMP, "/decidedAt"));
    assertDecision(
        with(a5(), "/evaluationStatus", "\"done\""), v(INVALID_ENUM_VALUE, "/evaluationStatus"));
    assertDecision(with(a5(), "/limitations", "[1]"), v(WRONG_JSON_TYPE, "/limitations/0"));
    assertDecision(with(a5(), "/limitations", "\"none\""), v(WRONG_JSON_TYPE, "/limitations"));
    assertDecision(with(a5(), "/errors", "{}"), v(WRONG_JSON_TYPE, "/errors"));
    assertDecision(
        with(a5(), "/requirementResults", "{}"), v(WRONG_JSON_TYPE, "/requirementResults"));
    assertDecision(
        with(a5(), "/requiredExtensions", "[]"), v(UNKNOWN_MEMBER, "/requiredExtensions"));
  }

  @Test
  @DisplayName("§11 AC-30 EC-13: result is required, nullable and one of the three results")
  void result() {
    assertDecision(without(a5(), "/result"), v(MISSING_MEMBER, ""));
    assertDecision(with(a5(), "/result", "\"OK\""), v(INVALID_ENUM_VALUE, "/result"));
    assertDecision(with(a5(), "/result", "\"fit\""), v(INVALID_ENUM_VALUE, "/result"));
    assertDecision(with(a5(), "/result", "1"), v(WRONG_JSON_TYPE, "/result"));
    for (String result : List.of("NOT_FIT", "NOT_ASSESSABLE")) {
      assertDecision(with(a5(), "/result", "\"" + result + "\""));
    }
  }

  @Test
  @DisplayName("§11 AC-31 EC-13: result and errors must fit the evaluation status")
  void statusForm() {
    assertDecision(with(a5(), "/result", "null"), v(DECISION_FORM_MISMATCH, "/result"));
    assertDecision(
        with(a5(), "/errors", get(error(), "/errors")), v(DECISION_FORM_MISMATCH, "/errors"));
    assertDecision(with(error(), "/result", "\"NOT_FIT\""), v(DECISION_FORM_MISMATCH, "/result"));
    assertDecision(with(error(), "/errors", "[]"), v(DECISION_FORM_MISMATCH, "/errors"));
    // error responses may retain partial results
    assertDecision(with(error(), "/requirementResults", get(a5(), "/requirementResults")));
    // no form check when the status itself is invalid
    assertDecision(
        with(with(a5(), "/evaluationStatus", "\"x\""), "/result", "null"),
        v(INVALID_ENUM_VALUE, "/evaluationStatus"));
  }

  @Test
  @DisplayName("§11 AC-32: an error entry has exactly code and message")
  void errors() {
    assertDecision(
        with(error(), "/errors/0", "{\"code\": \"POLICY_UNAVAILABLE\"}"),
        v(MISSING_MEMBER, "/errors/0"));
    assertDecision(with(error(), "/errors/0/detail", "1"), v(UNKNOWN_MEMBER, "/errors/0/detail"));
    assertDecision(
        with(error(), "/errors/0/code", "\"bad\""), v(INVALID_REASON_CODE, "/errors/0/code"));
    assertDecision(with(error(), "/errors/0/code", "1"), v(WRONG_JSON_TYPE, "/errors/0/code"));
    assertDecision(
        with(error(), "/errors/0/message", "1"), v(WRONG_JSON_TYPE, "/errors/0/message"));
    assertDecision(with(error(), "/errors/0", "\"E\""), v(WRONG_JSON_TYPE, "/errors/0"));
  }

  @Test
  @DisplayName("§11 AC-33 AC-6: requirement result members, unique IDs and unique reasons")
  void requirementResults() {
    assertDecision(
        with(a5(), "/requirementResults/1/id", "\"schema\""),
        v(DUPLICATE_LOCAL_ID, "/requirementResults/1/id"));
    assertDecision(with(a5(), RR + "/id", "\"1\""), v(INVALID_LOCAL_ID, RR + "/id"));
    assertDecision(with(a5(), RR + "/outcome", "\"pass\""), v(INVALID_ENUM_VALUE, RR + "/outcome"));
    for (String[] pair :
        List.of(
            new String[] {"FAIL", "PREDICATE_VIOLATED"},
            new String[] {"UNKNOWN", "NO_ADMISSIBLE_EVIDENCE"},
            new String[] {"UNKNOWN", "UNSUPPORTED_DEFINITION"},
            new String[] {"CONFLICT", "CONFLICTING_EVIDENCE"})) {
      JsonValue d = with(a5(), RR + "/outcome", "\"" + pair[0] + "\"");
      assertDecision(with(d, RR + "/reasons", "[\"" + pair[1] + "\"]"));
    }
    assertDecision(with(a5(), RR + "/reasons", "[]"), v(EMPTY_ARRAY, RR + "/reasons"));
    assertDecision(
        with(a5(), RR + "/reasons", "[\"PREDICATE_SATISFIED\", \"PREDICATE_SATISFIED\"]"),
        v(DUPLICATE_ENTRY, RR + "/reasons/1"));
    assertDecision(without(a5(), RR + "/excludedTrace"), v(MISSING_MEMBER, RR));
    assertDecision(with(a5(), RR + "/weight", "1"), v(UNKNOWN_MEMBER, RR + "/weight"));
    assertDecision(with(a5(), RR, "[]"), v(WRONG_JSON_TYPE, RR));
  }

  @Test
  @DisplayName("§11 AC-34: accepted and excluded trace entries")
  void traces() {
    assertDecision(
        with(a5(), ACC + "/report", "\"https://validator.example/reports/2026-0042#x\""),
        v(FRAGMENT_NOT_ALLOWED, ACC + "/report"));
    assertDecision(
        with(a5(), ACC + "/report", "\"http://validator.example/reports/2026-0042\""),
        v(HTTPS_REQUIRED, ACC + "/report"));
    assertDecision(
        with(a5(), ACC + "/assertion", "\"1a\""), v(INVALID_LOCAL_ID, ACC + "/assertion"));
    assertDecision(without(a5(), ACC + "/assertion"), v(MISSING_MEMBER, ACC));
    assertDecision(
        with(a5(), ACC + "/predicate", "\"UNKNOWN\""), v(INVALID_ENUM_VALUE, ACC + "/predicate"));
    assertDecision(with(a5(), ACC + "/predicate", "\"FAIL\""));
    assertDecision(with(a5(), ACC + "/reasons", "[]"), v(UNKNOWN_MEMBER, ACC + "/reasons"));
    String ex = RR + "/excludedTrace/0";
    JsonValue excluded = with(a5(), ex, EXCLUDED);
    assertDecision(excluded);
    assertThat(FitnessDecision.read(excluded).value().toJson()).isEqualTo(excluded);
    assertDecision(with(excluded, ex + "/assertion", "\"conformity\""));
    assertDecision(with(excluded, ex + "/reasons", "[]"), v(EMPTY_ARRAY, ex + "/reasons"));
    assertDecision(with(excluded, ex + "/reasons", "[\"EXPIRED\", \"EXPIRED\"]"));
    assertDecision(without(excluded, ex + "/reasons"), v(MISSING_MEMBER, ex));
    assertDecision(with(excluded, ex + "/report", "\"r\""), v(INVALID_URI, ex + "/report"));
    assertDecision(
        with(excluded, ex + "/predicate", "\"PASS\""), v(UNKNOWN_MEMBER, ex + "/predicate"));
  }

  @ParameterizedTest(name = "§11 AC-35 EC-14: reason code \"{0}\" is INVALID_REASON_CODE")
  @ValueSource(strings = {"predicate_satisfied", "", "1CODE", "_CODE", "CODE-1", "CODE 1", "Ä"})
  void invalidReasonCode(String code) {
    assertDecision(
        with(a5(), RR + "/reasons/0", "\"" + code + "\""),
        v(INVALID_REASON_CODE, RR + "/reasons/0"));
    String ex = RR + "/excludedTrace/0";
    assertDecision(
        with(with(a5(), ex, EXCLUDED), ex + "/reasons/0", "\"" + code + "\""),
        v(INVALID_REASON_CODE, ex + "/reasons/0"));
  }

  @Test
  @DisplayName(
      "§11 AC-35 EC-14 (off-specification#26): reason codes come from the closed list; X_ codes"
          + " only in addition")
  void closedReasonCodes() {
    assertDecision(
        with(a5(), RR + "/reasons/0", "\"MY_CUSTOM_CODE\""),
        v(INVALID_REASON_CODE, RR + "/reasons/0"));
    assertDecision(with(a5(), RR + "/reasons", "[\"PREDICATE_SATISFIED\", \"X_MY_CODE\"]"));
    assertDecision(
        with(a5(), RR + "/reasons", "[\"X_MY_CODE\"]"), v(INVALID_REASON_CODE, RR + "/reasons"));
    assertDecision(
        with(a5(), RR + "/reasons/0", "\"x_my_code\""), v(INVALID_REASON_CODE, RR + "/reasons/0"));
    assertDecision(
        with(a5(), RR + "/reasons", "[\"PREDICATE_SATISFIED\", \"REVOKED\"]"),
        v(UNSUPPORTED_EXTENSION, RR + "/reasons/1"));
    assertDecision(
        with(error(), "/errors/0/code", "\"X_POLICY\""), v(INVALID_REASON_CODE, "/errors"));
    assertDecision(
        with(error(), "/errors/0/code", "\"BAD_PROFILE\""),
        v(INVALID_REASON_CODE, "/errors/0/code"));
    assertDecision(with(a5(), RR + "/reasons/0", "7"), v(WRONG_JSON_TYPE, RR + "/reasons/0"));
    String ex = RR + "/excludedTrace/0";
    assertDecision(
        with(with(a5(), ex, EXCLUDED), ex + "/reasons", "[\"X_MY_CODE\"]"),
        v(INVALID_REASON_CODE, ex + "/reasons"));
  }

  @Test
  @DisplayName("§11 (off-specification#26): the reasons explain the outcome, and no other outcome")
  void reasonsFitOutcome() {
    assertDecision(
        with(a5(), RR + "/reasons", "[\"PREDICATE_VIOLATED\"]"),
        v(INVALID_REASON_CODE, RR + "/reasons"));
    assertDecision(
        with(a5(), RR + "/reasons", "[\"PREDICATE_SATISFIED\", \"PREDICATE_VIOLATED\"]"),
        v(INVALID_REASON_CODE, RR + "/reasons"));
    assertDecision(with(a5(), RR + "/reasons", "[\"PREDICATE_SATISFIED\", \"INVALID_VALUE\"]"));
    JsonValue unknown = with(a5(), RR + "/outcome", "\"UNKNOWN\"");
    assertDecision(
        with(unknown, RR + "/reasons", "[\"NO_ADMISSIBLE_EVIDENCE\", \"UNSUPPORTED_DEFINITION\"]"));
  }

  @Test
  @DisplayName(
      "§11 AC-36: outcomes against traces and result, decidedAt against evaluatedAt are not"
          + " checked")
  void semanticsNotChecked() {
    JsonValue d = with(a5(), RR + "/outcome", "\"FAIL\"");
    d = with(d, RR + "/reasons", "[\"PREDICATE_VIOLATED\"]");
    d = with(d, RR + "/acceptedTrace", "[]");
    d = with(d, "/decidedAt", "\"1970-01-01T00:00:00Z\"");
    d = with(d, "/result", "\"NOT_ASSESSABLE\"");
    assertDecision(d);
  }

  @Test
  @DisplayName("§11 §2.2 AC-39: advisory and statusChecks are UNSUPPORTED_EXTENSION in a decision")
  void extensions() {
    assertDecision(
        with(a5(), RR + "/advisory", "true"), v(UNSUPPORTED_EXTENSION, RR + "/advisory"));
    assertDecision(
        with(a5(), "/statusChecks", "[{\"status\": 1}]"),
        v(UNSUPPORTED_EXTENSION, "/statusChecks"));
  }
}
