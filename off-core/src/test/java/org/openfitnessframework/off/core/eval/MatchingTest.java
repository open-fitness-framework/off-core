package org.openfitnessframework.off.core.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.eval.DecisionFixtures.*;
import static org.openfitnessframework.off.core.eval.EvalFixtures.*;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.AcceptedTraceEntry;
import org.openfitnessframework.off.core.model.DecisionResult;
import org.openfitnessframework.off.core.model.ExcludedTraceEntry;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.model.PredicateResult;
import org.openfitnessframework.off.core.model.RequirementOutcome;
import org.openfitnessframework.off.core.model.RequirementResult;

/** Step 6: matching, unsupported definitions, reports excluded before matching (AC-7 – AC-12). */
class MatchingTest {

  static final String A = "https://validator.example/reports/a.jwt";
  static final String B = "https://validator.example/reports/b.jwt";
  static final String C = "https://validator.example/reports/c.jwt";
  static final String RA = "https://validator.example/reports/ra";
  static final String RB = "https://validator.example/reports/rb";

  @Test
  @DisplayName(
      "§5.2 / §10.3 AC-7: a record matches with the same definition and JCS-equal parameters"
          + " (member order does not matter)")
  void exactMatch() {
    Case c = decisionCase();
    JsonValue r =
        with(
            report(RA),
            TEST + "/parameters/schema",
            "{\"digest\": {\"value\":"
                + " \"8c7d89a497a7ec7fb81ce027b07bd0d9d5776c9e28f279322454345e74d3b51d\","
                + " \"algorithm\": \"sha-256\"}, \"id\": \"https://schemas.example.org/buildings/2.1\"}");
    c.report(A, sign(r));
    FitnessDecision d = decide(c);
    assertThat(result(d, "schema").acceptedTrace())
        .containsExactly(new AcceptedTraceEntry(RA, "conformity", PredicateResult.PASS));
    assertThat(result(d, "height-completeness").acceptedTrace())
        .containsExactly(new AcceptedTraceEntry(RA, "heightCompleteness", PredicateResult.PASS));
    // records of the other definition are not listed (AC-8)
    assertThat(result(d, "schema").excludedTrace()).isEmpty();
    assertThat(result(d, "height-completeness").excludedTrace()).isEmpty();
  }

  @Test
  @DisplayName(
      "§10.3 / §15.1 AC-8: same definition with other parameters → PARAMETERS_MISMATCH, no"
          + " conflict")
  void parametersMismatch() {
    Case c = decisionCase();
    c.report(A, sign(with(report(RA), MEASUREMENT + "/parameters/attribute", "\"width\"")));
    FitnessDecision d = decide(c);
    RequirementResult height = result(d, "height-completeness");
    assertThat(height.outcome()).isEqualTo(RequirementOutcome.UNKNOWN);
    assertThat(height.reasons()).containsExactly("NO_ADMISSIBLE_EVIDENCE");
    assertThat(height.excludedTrace())
        .containsExactly(
            new ExcludedTraceEntry(RA, "heightCompleteness", List.of("PARAMETERS_MISMATCH")));
    assertThat(result(d, "schema").outcome()).isEqualTo(RequirementOutcome.PASS);
  }

  @Test
  @DisplayName(
      "§10.3 AC-8 / EC-5: a record exactly matching another requirement is not listed with"
          + " PARAMETERS_MISMATCH; one matching none is listed at every requirement of its"
          + " definition")
  void exceptionForOtherRequirement() {
    Case c =
        decisionCase()
            .profile(
                append(
                    profileTree(),
                    "/requirements",
                    completenessRequirement("width-completeness", "width", "0.5")));
    JsonValue r =
        append(
            report(RA),
            "/credentialSubject/offReport/assertions",
            completenessRecord("lengthCompleteness", "length", "0.9"));
    c.report(A, sign(r));
    FitnessDecision d = decide(c);
    assertThat(result(d, "height-completeness").acceptedTrace())
        .containsExactly(new AcceptedTraceEntry(RA, "heightCompleteness", PredicateResult.PASS));
    assertThat(result(d, "height-completeness").excludedTrace())
        .containsExactly(
            new ExcludedTraceEntry(RA, "lengthCompleteness", List.of("PARAMETERS_MISMATCH")));
    assertThat(result(d, "width-completeness").excludedTrace())
        .containsExactly(
            new ExcludedTraceEntry(RA, "lengthCompleteness", List.of("PARAMETERS_MISMATCH")));
    assertThat(result(d, "width-completeness").reasons()).containsExactly("NO_ADMISSIBLE_EVIDENCE");
  }

  @Test
  @DisplayName(
      "§10.3 / §11 / §15.1 AC-9: an unsupported definition → UNKNOWN UNSUPPORTED_DEFINITION,"
          + " its records excluded with UNSUPPORTED_DEFINITION")
  void unsupportedDefinition() {
    Case c = decisionCase();
    c.definitions = supported(completenessEntry());
    c.report(A, sign(report(RA)));
    FitnessDecision d = decide(c);
    RequirementResult schema = result(d, "schema");
    assertThat(schema.outcome()).isEqualTo(RequirementOutcome.UNKNOWN);
    assertThat(schema.reasons()).containsExactly("UNSUPPORTED_DEFINITION");
    assertThat(schema.acceptedTrace()).isEmpty();
    assertThat(schema.excludedTrace())
        .containsExactly(
            new ExcludedTraceEntry(RA, "conformity", List.of("UNSUPPORTED_DEFINITION")));
    assertThat(result(d, "height-completeness").outcome()).isEqualTo(RequirementOutcome.PASS);
    assertThat(d.result()).isEqualTo(DecisionResult.NOT_ASSESSABLE);
  }

  @Test
  @DisplayName(
      "§10.3 AC-9: an unsupported definition is not admitted: an unauthorized record is still"
          + " only UNSUPPORTED_DEFINITION")
  void unsupportedNoAdmission() {
    Case c = decisionCase();
    c.definitions = supported(completenessEntry());
    c.policy(without(policyTree(), "/trustedIssuers/0/allowedDefinitions/0")); // conformity removed
    c.report(A, sign(report(RA)));
    FitnessDecision d = decide(c);
    assertThat(result(d, "schema").excludedTrace())
        .containsExactly(
            new ExcludedTraceEntry(RA, "conformity", List.of("UNSUPPORTED_DEFINITION")));
  }

  @Test
  @DisplayName(
      "§10.2 / §11 AC-10 / EC-6: an unauthenticated report is listed at every requirement with"
          + " its ArtifactRef id, without assertion")
  void unauthenticatedAtEveryRequirement() {
    Case c =
        decisionCase()
            .profile(
                append(
                    profileTree(),
                    "/requirements",
                    completenessRequirement("width-completeness", "width", "0.5")));
    c.report(A, sign(jcs(report(RA)), KID, 2)); // INVALID_SIGNATURE
    FitnessDecision d = decide(c);
    for (RequirementResult r : d.requirementResults()) {
      assertThat(r.excludedTrace())
          .as(r.id())
          .containsExactly(new ExcludedTraceEntry(A, null, List.of("INVALID_SIGNATURE")));
      assertThat(r.reasons()).containsExactly("NO_ADMISSIBLE_EVIDENCE");
    }
  }

  @Test
  @DisplayName(
      "§10.2 / §11 AC-10 / EC-6: an authenticated excluded report is listed only at the"
          + " requirements of its records' definitions, with its payload id and all reasons")
  void authenticatedAtAffectedRequirements() {
    Case c =
        decisionCase()
            .profile(
                append(
                    profileTree(),
                    "/requirements",
                    completenessRequirement("width-completeness", "width", "0.5")))
            .request(r ->
                with(
                    r,
                    "/subject/snapshotId",
                    "\"https://data.city.example/buildings/snapshots/2026-11-15\""));
    c.report(A, sign(without(report(RA), TEST)));
    FitnessDecision d = decide(c);
    ExcludedTraceEntry entry = new ExcludedTraceEntry(RA, null, List.of("SUBJECT_MISMATCH"));
    assertThat(result(d, "schema").excludedTrace()).isEmpty();
    assertThat(result(d, "height-completeness").excludedTrace()).containsExactly(entry);
    assertThat(result(d, "width-completeness").excludedTrace()).containsExactly(entry);
  }

  @Test
  @DisplayName(
      "§10.2 / §11 AC-10: an authenticated report with several reasons keeps them in PROJ-9"
          + " order")
  void allPreparationReasons() {
    Case c =
        decisionCase()
            .request(r ->
                with(
                    with(
                        r,
                        "/subject/snapshotId",
                        "\"https://data.city.example/buildings/snapshots/2026-11-15\""),
                    "/evaluatedAt",
                    "\"2027-11-02T10:00:00Z\""));
    c.report(A, sign(report(RA)));
    FitnessDecision d = decide(c, Instant.parse("2027-11-02T10:00:00Z"));
    assertThat(result(d, "schema").excludedTrace())
        .containsExactly(new ExcludedTraceEntry(RA, null, List.of("SUBJECT_MISMATCH", "EXPIRED")));
  }

  @Test
  @DisplayName(
      "§10.2 / §11 AC-10 / EC-7: quarantined variants are each listed with"
          + " REPORT_ID_EQUIVOCATION at the requirements of their records")
  void quarantinedVariants() {
    Case c = decisionCase();
    c.report(A, sign(measurementOnly(RA, "0.99")));
    c.report(B, sign(measurementOnly(RA, "0.97")));
    FitnessDecision d = decide(c);
    ExcludedTraceEntry entry = new ExcludedTraceEntry(RA, null, List.of("REPORT_ID_EQUIVOCATION"));
    assertThat(result(d, "height-completeness").excludedTrace()).containsExactly(entry, entry);
    assertThat(result(d, "height-completeness").acceptedTrace()).isEmpty();
    assertThat(result(d, "schema").excludedTrace()).isEmpty();
  }

  @Test
  @DisplayName("§10.1 / §11 AC-11: duplicates appear in no trace and get one limitation line each")
  void duplicates() {
    Case c = decisionCase();
    byte[] jws = sign(report(RA));
    var ref = c.report(A, jws);
    c.reference(ref);
    c.report(B, signSpaced(report(RA)));
    FitnessDecision d = decide(c);
    assertThat(result(d, "schema").acceptedTrace()).hasSize(1);
    assertThat(result(d, "schema").excludedTrace()).isEmpty();
    assertThat(result(d, "height-completeness").acceptedTrace()).hasSize(1);
    PreparedEvaluation prepared = c.prepared();
    var primary =
        prepared.inventory().stream()
            .filter(e -> e instanceof InventoryEntry.Applicable)
            .findFirst()
            .orElseThrow()
            .ref()
            .id();
    String other = primary.equals(A) ? B : A;
    assertThat(d.limitations())
        .containsExactly(
            SUBMITTED_ONLY,
            NO_REVOCATION,
            "Report " + A + " is a duplicate of " + primary + " and was counted once.",
            "Report " + other + " is a duplicate of " + primary + " and was counted once.");
  }

  @Test
  @DisplayName(
      "§11 AC-12: reports without a record for any requirement appear in no trace and are"
          + " counted in one limitation line")
  void irrelevantReports() {
    Case c = decisionCase();
    String otherDefinition =
        "{\"id\": \"https://defs.example.org/off/other/1.0\", \"digest\": {\"algorithm\":"
            + " \"sha-256\", \"value\":"
            + " \"0000000000000000000000000000000000000000000000000000000000000000\"}}";
    c.report(
        A,
        sign(
            with(
                with(report(RA), TEST + "/definition", otherDefinition),
                MEASUREMENT + "/definition",
                otherDefinition)));
    c.report(
        B,
        sign(
            with(
                measurementOnly(RB, "0.5"),
                MEASUREMENT.replace("/1", "/0") + "/definition",
                otherDefinition)));
    c.report(C, sign(report("https://validator.example/reports/rc")));
    FitnessDecision d = decide(c);
    for (RequirementResult r : d.requirementResults()) {
      assertThat(r.excludedTrace()).isEmpty();
      assertThat(r.acceptedTrace()).hasSize(1);
    }
    assertThat(d.limitations())
        .containsExactly(
            SUBMITTED_ONLY,
            NO_REVOCATION,
            "2 submitted report(s) contained no record for any requirement.");
  }

  @Test
  @DisplayName(
      "§11 AC-12: a report whose only relevant record has other parameters is not irrelevant")
  void parametersMismatchIsRelevant() {
    Case c = decisionCase();
    c.report(
        A,
        sign(
            with(
                measurementOnly(RA, "0.99"),
                "/credentialSubject/offReport/assertions/0/parameters/attribute",
                "\"width\"")));
    FitnessDecision d = decide(c);
    assertThat(d.limitations()).containsExactly(SUBMITTED_ONLY, NO_REVOCATION);
  }

  @Test
  @DisplayName(
      "§11 AC-10: an unauthenticated report whose ArtifactRef id cannot be a trace report is"
          + " accounted for in limitations; the decision stays valid")
  void unnameableReport() {
    Case c = decisionCase();
    c.reference(pin("urn:example:report-1", sign(report(RA))));
    c.reference(pin("https://validator.example/reports/x.jwt#frag", sign(report(RA))));
    FitnessDecision d = decide(c);
    for (RequirementResult r : d.requirementResults()) {
      assertThat(r.excludedTrace()).isEmpty();
    }
    assertThat(d.limitations())
        .containsExactly(
            SUBMITTED_ONLY,
            NO_REVOCATION,
            "Report https://validator.example/reports/x.jwt#frag was excluded before matching"
                + " (REPORT_UNAVAILABLE) and cannot be named in a trace.",
            "Report urn:example:report-1 was excluded before matching (REPORT_UNAVAILABLE) and"
                + " cannot be named in a trace.");
  }

  @Test
  @DisplayName("§10.2 / §11 AC-10: a report that is not found is listed with its ArtifactRef id")
  void notFoundListed() {
    Case c = decisionCase();
    c.reference(pin(A, sign(report(RA))));
    FitnessDecision d = decide(c);
    assertThat(result(d, "schema").excludedTrace())
        .containsExactly(new ExcludedTraceEntry(A, null, List.of("REPORT_UNAVAILABLE")));
  }

  @Test
  @Timeout(60)
  @DisplayName(
      "§10.3 / §13 AC-8: many requirements and records of one definition are matched without"
          + " quadratic re-serialization")
  void manyRequirementsAndRecords() {
    JsonValue profile = completenessOnly();
    for (int i = 0; i < 60; i++) {
      profile = append(profile, "/requirements", completenessRequirement("r" + i, "a" + i, "0.5"));
    }
    JsonValue r = measurementOnly(RA, "0.99");
    for (int i = 0; i < 400; i++) {
      r =
          append(
              r,
              "/credentialSubject/offReport/assertions",
              completenessRecord("m" + i, "b" + i, "0.9"));
    }
    Case c = decisionCase().profile(profile);
    c.report(A, sign(r));
    FitnessDecision d = decide(c);
    assertThat(d.requirementResults()).hasSize(61);
    assertThat(result(d, "height-completeness").outcome()).isEqualTo(RequirementOutcome.PASS);
    assertThat(result(d, "height-completeness").excludedTrace()).hasSize(400);
    assertThat(result(d, "r0").excludedTrace()).hasSize(400); // heightCompleteness matches exactly
  }
}
