package org.openfitnessframework.off.core.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.eval.DecisionFixtures.*;
import static org.openfitnessframework.off.core.eval.EvalFixtures.*;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.AcceptedTraceEntry;
import org.openfitnessframework.off.core.model.DecisionResult;
import org.openfitnessframework.off.core.model.EvaluationStatus;
import org.openfitnessframework.off.core.model.ExcludedTraceEntry;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.model.PredicateResult;
import org.openfitnessframework.off.core.model.RequirementOutcome;
import org.openfitnessframework.off.core.model.RequirementResult;

/** Step 8: requirement outcomes and aggregation (AC-20 – AC-23, EC-1 – EC-3, EC-10). */
class OutcomeTest {

  static final String RA = "https://validator.example/reports/ra";
  static final String RB = "https://validator.example/reports/rb";
  static final String RC = "https://validator.example/reports/rc";
  static final String HEIGHT = "height-completeness";

  private static FitnessDecision decideWith(Case c, JsonValue... reports) {
    int i = 0;
    for (JsonValue r : reports) {
      c.report("https://validator.example/reports/" + i++ + ".jwt", sign(r));
    }
    return decide(c);
  }

  @Test
  @DisplayName("§10.4 AC-20: ≥ 1 PASS and no FAIL → PASS PREDICATE_SATISFIED")
  void pass() {
    RequirementResult r = result(decideWith(decisionCase(), measurementOnly(RA, "0.99")), HEIGHT);
    assertThat(r.outcome()).isEqualTo(RequirementOutcome.PASS);
    assertThat(r.reasons()).containsExactly("PREDICATE_SATISFIED");
  }

  @Test
  @DisplayName("§10.4 AC-20: ≥ 1 FAIL and no PASS → FAIL PREDICATE_VIOLATED")
  void fail() {
    RequirementResult r = result(decideWith(decisionCase(), measurementOnly(RA, "0.97")), HEIGHT);
    assertThat(r.outcome()).isEqualTo(RequirementOutcome.FAIL);
    assertThat(r.reasons()).containsExactly("PREDICATE_VIOLATED");
  }

  @Test
  @DisplayName("§10.4 AC-20: PASS and FAIL → CONFLICT CONFLICTING_EVIDENCE, both kept")
  void conflict() {
    FitnessDecision d =
        decideWith(decisionCase(), measurementOnly(RB, "0.97"), measurementOnly(RA, "0.99"));
    RequirementResult r = result(d, HEIGHT);
    assertThat(r.outcome()).isEqualTo(RequirementOutcome.CONFLICT);
    assertThat(r.reasons()).containsExactly("CONFLICTING_EVIDENCE");
    assertThat(r.acceptedTrace())
        .containsExactly(
            new AcceptedTraceEntry(RA, "heightCompleteness", PredicateResult.PASS),
            new AcceptedTraceEntry(RB, "heightCompleteness", PredicateResult.FAIL));
    assertThat(d.result()).isEqualTo(DecisionResult.NOT_ASSESSABLE);
  }

  @Test
  @DisplayName(
      "§10.3 / §10.4 AC-21: UNKNOWN reasons are NO_ADMISSIBLE_EVIDENCE then the distinct"
          + " non-decisive reasons in fixed order; exclusion reasons are not repeated")
  void unknownReasons() {
    String report = "https://validator.example/reports/r";
    FitnessDecision d =
        decideWith(
            decisionCase(),
            testOnly(report + "1", "{\"outcome\": \"earl:untested\"}"),
            testOnly(report + "2", "{\"outcome\": \"earl:inapplicable\"}"),
            testOnly(report + "3", "{\"outcome\": \"earl:cantTell\"}"),
            testOnly(
                report + "4", "{\"outcome\": \"earl:cantTell\", \"reason\": \"EXECUTION_ERROR\"}"),
            testOnly(report + "5", "{\"outcome\": \"earl:untested\"}"),
            with(
                testOnly(report + "6", "{\"outcome\": \"earl:passed\"}"),
                "/credentialSubject/offReport/assessment/endedAt",
                "\"2020-01-01T00:00:00Z\""));
    RequirementResult r = result(d, "schema");
    assertThat(r.outcome()).isEqualTo(RequirementOutcome.UNKNOWN);
    assertThat(r.reasons())
        .containsExactly(
            "NO_ADMISSIBLE_EVIDENCE",
            "EXECUTION_ERROR",
            "INCONCLUSIVE",
            "INAPPLICABLE",
            "NOT_EXECUTED");
    assertThat(r.excludedTrace()).hasSize(6);
    assertThat(r.excludedTrace().get(5))
        .isEqualTo(new ExcludedTraceEntry(report + "6", "conformity", List.of("STALE_ASSESSMENT")));
  }

  @Test
  @DisplayName("§10.5 AC-22: all PASS → FIT, completed, no errors")
  void fit() {
    FitnessDecision d = decideWith(decisionCase(), report(RA));
    assertThat(d.result()).isEqualTo(DecisionResult.FIT);
    assertThat(d.evaluationStatus()).isEqualTo(EvaluationStatus.COMPLETED);
    assertThat(d.errors()).isEmpty();
  }

  @Test
  @DisplayName("§10.5 AC-22 / EC-2: FAIL and CONFLICT → NOT_FIT")
  void failAndConflict() {
    FitnessDecision d =
        decideWith(
            decisionCase(),
            measurementOnly(RA, "0.99"),
            with(measured(RB, "0.97"), TEST + "/result", "{\"outcome\": \"earl:failed\"}"));
    assertThat(result(d, "schema").outcome()).isEqualTo(RequirementOutcome.FAIL);
    assertThat(result(d, HEIGHT).outcome()).isEqualTo(RequirementOutcome.CONFLICT);
    assertThat(d.result()).isEqualTo(DecisionResult.NOT_FIT);
  }

  @Test
  @DisplayName("§10.5 AC-22: PASS and UNKNOWN → NOT_ASSESSABLE")
  void passAndUnknown() {
    FitnessDecision d = decideWith(decisionCase(), measurementOnly(RA, "0.99"));
    assertThat(result(d, "schema").outcome()).isEqualTo(RequirementOutcome.UNKNOWN);
    assertThat(d.result()).isEqualTo(DecisionResult.NOT_ASSESSABLE);
  }

  @Test
  @DisplayName("§10.5 / §11 AC-23: one result per requirement, in profile order")
  void profileOrder() {
    JsonValue profile = profileTree();
    JsonValue swapped =
        with(
            with(profile, "/requirements/0", requirementAt(profile, 1)),
            "/requirements/1",
            requirementAt(profile, 0));
    swapped =
        append(swapped, "/requirements", completenessRequirement("a-first-by-name", "width", "0"));
    FitnessDecision d = decideWith(decisionCase().profile(swapped), report(RA));
    assertThat(d.requirementResults())
        .extracting(RequirementResult::id)
        .containsExactly(HEIGHT, "schema", "a-first-by-name");
  }

  private static JsonValue requirementAt(JsonValue profile, int i) {
    JsonValue requirements =
        java.util.Objects.requireNonNull(
            ((org.openfitnessframework.off.core.json.JsonObject) profile)
                .members()
                .get("requirements"));
    return ((org.openfitnessframework.off.core.json.JsonArray) requirements).elements().get(i);
  }

  @Test
  @DisplayName(
      "§10.4 / §10.5 EC-1: no reports → every requirement UNKNOWN NO_ADMISSIBLE_EVIDENCE,"
          + " NOT_ASSESSABLE")
  void noReports() {
    FitnessDecision d = decide(decisionCase());
    for (RequirementResult r : d.requirementResults()) {
      assertThat(r.outcome()).isEqualTo(RequirementOutcome.UNKNOWN);
      assertThat(r.reasons()).containsExactly("NO_ADMISSIBLE_EVIDENCE");
      assertThat(r.acceptedTrace()).isEmpty();
      assertThat(r.excludedTrace()).isEmpty();
    }
    assertThat(d.result()).isEqualTo(DecisionResult.NOT_ASSESSABLE);
    assertThat(d.limitations()).containsExactly(SUBMITTED_ONLY, NO_REVOCATION);
  }

  @Test
  @DisplayName("§10.4 EC-3: two different values that both satisfy gte 0.98 → PASS, no conflict")
  void differingPasses() {
    RequirementResult r =
        result(
            decideWith(decisionCase(), measurementOnly(RA, "0.99"), measurementOnly(RB, "0.985")),
            HEIGHT);
    assertThat(r.outcome()).isEqualTo(RequirementOutcome.PASS);
    assertThat(r.acceptedTrace()).hasSize(2);
  }

  @Test
  @DisplayName(
      "§5.3 / §8.2 / §11 EC-10 / AC-24: unsatisfiable methods → UNKNOWN, records excluded with"
          + " METHOD_NOT_ALLOWED, one limitation line naming the requirement")
  void unsatisfiableMethods() {
    String m1 =
        "{\"id\": \"https://validator.example/methods/a/1\", \"digest\": {\"algorithm\":"
            + " \"sha-256\", \"value\":"
            + " \"1111111111111111111111111111111111111111111111111111111111111111\"}}";
    String m2 = m1.replace("/a/1", "/b/1");
    Case c =
        decisionCase()
            .profile(
                with(
                    profileTree(),
                    "/requirements/1/evidence",
                    "{\"allowedMethods\": [" + m1 + "]}"))
            .policy(with(policyTree(), "/allowedMethods", "[" + m2 + "]"));
    FitnessDecision d = decideWith(c, measurementOnly(RA, "0.99"));
    RequirementResult r = result(d, HEIGHT);
    assertThat(r.outcome()).isEqualTo(RequirementOutcome.UNKNOWN);
    assertThat(r.excludedTrace())
        .containsExactly(
            new ExcludedTraceEntry(RA, "heightCompleteness", List.of("METHOD_NOT_ALLOWED")));
    assertThat(d.limitations())
        .containsExactly(
            SUBMITTED_ONLY,
            NO_REVOCATION,
            "Requirement height-completeness: allowedMethods of profile and policy have no common"
                + " entry; no evidence can be admitted.");
  }

  @Test
  @DisplayName(
      "§5.3 / §11 AC-24: several causes of one requirement are joined in one line with \"; \"")
  void severalCauses() {
    String m1 =
        "{\"id\": \"https://validator.example/methods/a/1\", \"digest\": {\"algorithm\":"
            + " \"sha-256\", \"value\":"
            + " \"1111111111111111111111111111111111111111111111111111111111111111\"}}";
    Case c =
        decisionCase()
            .profile(
                with(
                    profileTree(),
                    "/requirements/0/evidence",
                    "{\"allowedIssuers\": [\"https://nobody.example/issuer\"], \"allowedMethods\":"
                        + " ["
                        + m1
                        + "]}"));
    c.policy(with(policyTree(), "/allowedMethods", "[" + m1.replace("/a/1", "/b/1") + "]"));
    FitnessDecision d = decideWith(c, report(RA));
    assertThat(d.limitations().get(2))
        .isEqualTo(
            "Requirement schema: allowedIssuers of the profile names no trusted issuer of the"
                + " policy; allowedMethods of profile and policy have no common entry; no evidence"
                + " can be admitted.");
    assertThat(result(d, "schema").excludedTrace().getFirst().reasons())
        .containsExactly("UNTRUSTED_ISSUER", "METHOD_NOT_ALLOWED");
  }
}
