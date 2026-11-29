package org.openfitnessframework.off.core.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.eval.DecisionFixtures.*;
import static org.openfitnessframework.off.core.eval.EvalFixtures.*;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.definition.DefinitionPlugin;
import org.openfitnessframework.off.core.definition.ReportContext;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.AcceptedTraceEntry;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionDefinition;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.Condition;
import org.openfitnessframework.off.core.model.ExcludedTraceEntry;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.model.PredicateResult;
import org.openfitnessframework.off.core.model.RequirementOutcome;
import org.openfitnessframework.off.core.model.RequirementResult;
import org.openfitnessframework.off.core.value.ComparisonOperator;
import org.openfitnessframework.off.core.value.TypedValue;
import org.openfitnessframework.off.core.value.ValueType;

/** Step 7: admission, non-decisive outcomes and comparison (AC-13 – AC-19). */
class RecordAdmissionTest {

  static final String A = "https://validator.example/reports/a.jwt";
  static final String B = "https://validator.example/reports/b.jwt";
  static final String RA = "https://validator.example/reports/ra";
  static final String RB = "https://validator.example/reports/rb";
  static final String HEIGHT = "height-completeness";

  private static RequirementResult height(Case c, JsonValue... reports) {
    int i = 0;
    for (JsonValue r : reports) {
      c.report("https://validator.example/reports/" + i++ + ".jwt", sign(r));
    }
    return result(decide(c), HEIGHT);
  }

  @Test
  @DisplayName(
      "§8.2 / §10.3 AC-13 / EC-8: UNAUTHORIZED_DEFINITION and STALE_ASSESSMENT are both"
          + " reasons, in this order")
  void unauthorizedAndStale() {
    Case c = decisionCase().policy(without(policyTree(), "/trustedIssuers/0/allowedDefinitions/1"));
    JsonValue r =
        with(
            measurementOnly(RA, "0.99"),
            "/credentialSubject/offReport/assessment/endedAt",
            "\"2025-01-01T00:00:00Z\"");
    RequirementResult h = height(c, r);
    assertThat(h.excludedTrace())
        .containsExactly(
            new ExcludedTraceEntry(
                RA, "heightCompleteness", List.of("UNAUTHORIZED_DEFINITION", "STALE_ASSESSMENT")));
    assertThat(h.reasons()).containsExactly("NO_ADMISSIBLE_EVIDENCE");
  }

  @Test
  @DisplayName(
      "§7.1 / §8.2 / §10.3 AC-13 / AC-14: authorization, record check and admission reasons are"
          + " all collected in this order; repeated codes once")
  void allReasonsInOrder() {
    Case c = decisionCase().policy(without(policyTree(), "/trustedIssuers/0/allowedDefinitions/1"));
    JsonValue r =
        with(
            without(
                measurementOnly(RA, "1.5"), "/credentialSubject/offReport/assertions/0/details"),
            "/credentialSubject/offReport/assessment/endedAt",
            "\"2025-01-01T00:00:00Z\"");
    RequirementResult h = height(c, r);
    assertThat(h.excludedTrace())
        .containsExactly(
            new ExcludedTraceEntry(
                RA,
                "heightCompleteness",
                List.of("UNAUTHORIZED_DEFINITION", "INVALID_VALUE", "STALE_ASSESSMENT")));
    assertThat(h.acceptedTrace()).isEmpty();
  }

  @Test
  @DisplayName("§7.1 / §10.3 AC-13: a unit other than the definition's → UNIT_MISMATCH")
  void unitMismatch() {
    JsonValue r =
        with(
            measurementOnly(RA, "0.99"),
            "/credentialSubject/offReport/assertions/0/value/unit",
            "\"http://qudt.org/vocab/unit/PERCENT\"");
    assertThat(height(decisionCase(), r).excludedTrace())
        .containsExactly(
            new ExcludedTraceEntry(RA, "heightCompleteness", List.of("UNIT_MISMATCH")));
  }

  @Test
  @DisplayName(
      "§5.3 / §8.2 / §10.3 AC-13: an issuer excluded by allowedIssuers, a method not allowed →"
          + " UNTRUSTED_ISSUER, METHOD_NOT_ALLOWED")
  void constraintReasons() {
    String method =
        "{\"id\": \"https://validator.example/methods/other/1\", \"digest\": {\"algorithm\":"
            + " \"sha-256\", \"value\":"
            + " \"1111111111111111111111111111111111111111111111111111111111111111\"}}";
    Case c =
        decisionCase()
            .profile(
                with(
                    profileTree(),
                    "/requirements/1/evidence",
                    "{\"allowedIssuers\": [\"https://validator.example/issuer\"],"
                        + " \"allowedMethods\": ["
                        + method
                        + "]}"));
    RequirementResult h = height(c, measurementOnly(RA, "0.99"));
    assertThat(h.excludedTrace())
        .containsExactly(
            new ExcludedTraceEntry(RA, "heightCompleteness", List.of("METHOD_NOT_ALLOWED")));
  }

  @Test
  @DisplayName(
      "§7.1 / §10.3 AC-13: plug-in INCONCLUSIVE and plug-in failure (EXECUTION_ERROR) exclude"
          + " the record")
  void pluginReasons() {
    DefinitionPlugin inconclusive = plugin(false);
    Case c = decisionCase();
    c.definitions = supported(conformityEntry(), completenessEntry(inconclusive));
    assertThat(height(c, measurementOnly(RA, "0.99")).excludedTrace())
        .containsExactly(new ExcludedTraceEntry(RA, "heightCompleteness", List.of("INCONCLUSIVE")));

    Case failing = decisionCase();
    failing.definitions = supported(conformityEntry(), completenessEntry(plugin(true)));
    RequirementResult h = height(failing, measurementOnly(RA, "0.99"));
    assertThat(h.excludedTrace())
        .containsExactly(
            new ExcludedTraceEntry(RA, "heightCompleteness", List.of("EXECUTION_ERROR")));
    // an exclusion reason is not a non-decisive reason of an admitted record (AC-21)
    assertThat(h.reasons()).containsExactly("NO_ADMISSIBLE_EVIDENCE");
  }

  private static DefinitionPlugin plugin(boolean fail) {
    return new DefinitionPlugin() {
      @Override
      public ArtifactRef definition() {
        return completenessRef();
      }

      @Override
      public List<Violation> checkRecord(
          AssertionRecord record, AssertionDefinition definition, ReportContext context) {
        if (fail) {
          throw new IllegalStateException("plug-in crashed");
        }
        return List.of(new Violation(ViolationCode.INCONCLUSIVE, "", "cannot decide"));
      }
    };
  }

  @Test
  @DisplayName(
      "§5.2 / §10.3 AC-15 / AC-17: earl:passed supplies true, earl:failed false; compared with"
          + " the condition → PASS / FAIL")
  void testValues() {
    Case pass = decisionCase();
    pass.report(A, sign(testOnly(RA, "{\"outcome\": \"earl:passed\"}")));
    assertThat(result(decide(pass), "schema").acceptedTrace())
        .containsExactly(new AcceptedTraceEntry(RA, "conformity", PredicateResult.PASS));
    Case fail = decisionCase();
    fail.report(A, sign(testOnly(RA, "{\"outcome\": \"earl:failed\"}")));
    RequirementResult r = result(decide(fail), "schema");
    assertThat(r.acceptedTrace())
        .containsExactly(new AcceptedTraceEntry(RA, "conformity", PredicateResult.FAIL));
    assertThat(r.outcome()).isEqualTo(RequirementOutcome.FAIL);
  }

  @Test
  @DisplayName(
      "§5.2 / §10.3 AC-15 / AC-17: a completed measurement supplies its value, compared exactly")
  void measurementValues() {
    assertThat(height(decisionCase(), measurementOnly(RA, "0.98")).acceptedTrace())
        .containsExactly(new AcceptedTraceEntry(RA, "heightCompleteness", PredicateResult.PASS));
    assertThat(height(decisionCase(), measurementOnly(RA, "0.979999999999")).acceptedTrace())
        .containsExactly(new AcceptedTraceEntry(RA, "heightCompleteness", PredicateResult.FAIL));
  }

  @ParameterizedTest(name = "§6.3 / §10.3 AC-16: test result {0} → {1}")
  @CsvSource(
      delimiter = '|',
      value = {
        "{\"outcome\": \"earl:cantTell\", \"reason\": \"EXECUTION_ERROR\"}|EXECUTION_ERROR",
        "{\"outcome\": \"earl:cantTell\", \"reason\": \"INCONCLUSIVE\"}|INCONCLUSIVE",
        "{\"outcome\": \"earl:cantTell\"}|INCONCLUSIVE",
        "{\"outcome\": \"earl:inapplicable\"}|INAPPLICABLE",
        "{\"outcome\": \"earl:untested\"}|NOT_EXECUTED"
      })
  void nonDecisiveTests(String result, String reason) {
    Case c = decisionCase();
    c.report(A, sign(testOnly(RA, result)));
    RequirementResult r = result(decide(c), "schema");
    assertThat(r.excludedTrace())
        .containsExactly(new ExcludedTraceEntry(RA, "conformity", List.of(reason)));
    assertThat(r.outcome()).isEqualTo(RequirementOutcome.UNKNOWN);
    assertThat(r.reasons()).containsExactly("NO_ADMISSIBLE_EVIDENCE", reason);
  }

  @ParameterizedTest(name = "§6.3 / §10.3 AC-16: measurement status {0} → {1}")
  @CsvSource({
    "error, EXECUTION_ERROR",
    "inconclusive, INCONCLUSIVE",
    "notExecuted, NOT_EXECUTED",
    "inapplicable, INAPPLICABLE"
  })
  void nonDecisiveMeasurements(String status, String reason) {
    JsonValue r =
        with(
            without(measurementOnly(RA, "0.99"), "/credentialSubject/offReport/assertions/0/value"),
            "/credentialSubject/offReport/assertions/0/executionStatus",
            "\"" + status + "\"");
    RequirementResult h = height(decisionCase(), r);
    assertThat(h.excludedTrace())
        .containsExactly(new ExcludedTraceEntry(RA, "heightCompleteness", List.of(reason)));
    assertThat(h.reasons()).containsExactly("NO_ADMISSIBLE_EVIDENCE", reason);
  }

  @Test
  @DisplayName(
      "§10.3 AC-18: a type or unit mismatch in the comparison → INVALID_VALUE / UNIT_MISMATCH,"
          + " never FAIL")
  void comparisonErrors() {
    Condition condition =
        new Condition(ComparisonOperator.GTE, new TypedValue(ValueType.DECIMAL, "0.98", UNITLESS));
    DecisionSteps.Comparison type =
        DecisionSteps.compare(new TypedValue(ValueType.INTEGER, "1", UNITLESS), condition);
    assertThat(type.predicate()).isNull();
    assertThat(type.reasons()).containsExactly("INVALID_VALUE");
    DecisionSteps.Comparison unit =
        DecisionSteps.compare(
            new TypedValue(ValueType.DECIMAL, "1", "http://qudt.org/vocab/unit/M"), condition);
    assertThat(unit.predicate()).isNull();
    assertThat(unit.reasons()).containsExactly("UNIT_MISMATCH");
    DecisionSteps.Comparison ok =
        DecisionSteps.compare(new TypedValue(ValueType.DECIMAL, "0.98", UNITLESS), condition);
    assertThat(ok.predicate()).isEqualTo(PredicateResult.PASS);
    assertThat(ok.reasons()).isEmpty();
  }

  @Test
  @DisplayName(
      "§10.3 AC-19: the same record matching two requirements is evaluated for each"
          + " independently")
  void sameRecordTwoRequirements() {
    String strict = completenessRequirement("strict-height", "height", "0.995");
    Case c = decisionCase().profile(append(profileTree(), "/requirements", strict));
    c.report(A, sign(measurementOnly(RA, "0.987")));
    FitnessDecision d = decide(c);
    assertThat(result(d, HEIGHT).acceptedTrace())
        .containsExactly(new AcceptedTraceEntry(RA, "heightCompleteness", PredicateResult.PASS));
    assertThat(result(d, "strict-height").acceptedTrace())
        .containsExactly(new AcceptedTraceEntry(RA, "heightCompleteness", PredicateResult.FAIL));
  }

  @Test
  @DisplayName(
      "§5.3 / §10.3 AC-13 / EC-4: admitted earl:untested and an excluded stale earl:passed →"
          + " UNKNOWN [NO_ADMISSIBLE_EVIDENCE, NOT_EXECUTED]")
  void untestedAndStale() {
    Case c =
        decisionCase()
            .profile(
                with(
                    profileTree(),
                    "/requirements/0/evidence",
                    "{\"maxAssessmentAgeSeconds\": 86400}"));
    c.report(
        A,
        sign(
            with(
                testOnly(RA, "{\"outcome\": \"earl:passed\"}"),
                "/credentialSubject/offReport/assessment/endedAt",
                "\"2026-11-01T00:00:00Z\"")));
    c.report(
        B,
        sign(
            with(
                with(
                    testOnly(RB, "{\"outcome\": \"earl:untested\"}"),
                    "/credentialSubject/offReport/issuedAt",
                    "\"2026-11-28T00:00:00Z\""),
                "/credentialSubject/offReport/assessment/endedAt",
                "\"2026-11-28T00:00:00Z\"")));
    RequirementResult r = result(decide(c), "schema");
    assertThat(r.outcome()).isEqualTo(RequirementOutcome.UNKNOWN);
    assertThat(r.reasons()).containsExactly("NO_ADMISSIBLE_EVIDENCE", "NOT_EXECUTED");
    assertThat(r.excludedTrace())
        .containsExactly(
            new ExcludedTraceEntry(RA, "conformity", List.of("STALE_ASSESSMENT")),
            new ExcludedTraceEntry(RB, "conformity", List.of("NOT_EXECUTED")));
  }
}
