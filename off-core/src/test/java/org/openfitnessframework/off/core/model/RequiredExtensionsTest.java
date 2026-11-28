package org.openfitnessframework.off.core.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openfitnessframework.off.core.ViolationCode.*;
import static org.openfitnessframework.off.core.model.Fixtures.BODY;
import static org.openfitnessframework.off.core.model.Fixtures.a1;
import static org.openfitnessframework.off.core.model.Fixtures.a2;
import static org.openfitnessframework.off.core.model.Fixtures.a2Body;
import static org.openfitnessframework.off.core.model.Fixtures.a3;
import static org.openfitnessframework.off.core.model.Fixtures.a4;
import static org.openfitnessframework.off.core.model.Fixtures.assertViolations;
import static org.openfitnessframework.off.core.model.Fixtures.v;
import static org.openfitnessframework.off.core.model.Fixtures.with;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonValue;

/**
 * PROJ-16: {@code requiredExtensions} is omitted when no extension is needed and, when present,
 * non-empty in every object (OFF 0.3 §4.1, decided in off-specification#11).
 */
class RequiredExtensionsTest {

  private static final String EMPTY = "/requiredExtensions";
  private static final String E4 = "[\"" + Extensions.E4 + "\"]";

  @Test
  @DisplayName("§4.1 PROJ-16 AC-1: [] in a report body is EMPTY_ARRAY, read on its own or inside")
  void reportBody() {
    assertViolations(
        FitnessReport.read(with(a2Body(), EMPTY, "[]")), v(EMPTY_ARRAY, "/requiredExtensions"));
    assertViolations(
        FitnessReportCredential.read(with(a2(), BODY + EMPTY, "[]")),
        v(EMPTY_ARRAY, BODY + "/requiredExtensions"));
  }

  @Test
  @DisplayName("§4.1 PROJ-16 AC-1 EC-3: building a report with an empty list is EMPTY_ARRAY")
  void reportBuilder() {
    FitnessReport a2 = FitnessReport.read(a2Body()).value();
    Validation<FitnessReport> built =
        FitnessReport.builder()
            .subject(a2.subject())
            .scope(a2.scope())
            .coverage(a2.coverage())
            .issuedAt(a2.issuedAt())
            .assessment(a2.assessment())
            .assertions(a2.assertions())
            .evidence(a2.evidence())
            .requiredExtensions(List.of())
            .build();
    assertViolations(built, v(EMPTY_ARRAY, "/requiredExtensions"));
    assertThatThrownBy(() ->
            new FitnessReport(
                a2.subject(),
                a2.scope(),
                a2.coverage(),
                a2.issuedAt(),
                a2.assessment(),
                a2.assertions(),
                a2.evidence(),
                List.of(),
                null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("§4.1 PROJ-16 AC-2 EC-3: [] in a trust policy is EMPTY_ARRAY, read and built")
  void trustPolicy() {
    assertViolations(TrustPolicy.read(with(a3(), EMPTY, "[]")), v(EMPTY_ARRAY, EMPTY));
    TrustPolicy p = TrustPolicy.read(a3()).value();
    assertViolations(
        TrustPolicy.builder()
            .id(p.id())
            .version(p.version())
            .trustedIssuers(p.trustedIssuers())
            .requiredExtensions(List.of())
            .build(),
        v(EMPTY_ARRAY, EMPTY));
  }

  @Test
  @DisplayName("§4.1 PROJ-16 AC-2 EC-3: [] in an evaluation request is EMPTY_ARRAY, read and built")
  void evaluationRequest() {
    assertViolations(EvaluationRequest.read(with(a4(), EMPTY, "[]")), v(EMPTY_ARRAY, EMPTY));
    EvaluationRequest q = EvaluationRequest.read(a4()).value();
    assertViolations(
        EvaluationRequest.builder()
            .id(q.id())
            .subject(q.subject())
            .scope(q.scope())
            .purpose(q.purpose())
            .profile(q.profile())
            .trustPolicy(q.trustPolicy())
            .evaluatedAt(q.evaluatedAt())
            .reportResources(q.reportResources())
            .requiredExtensions(List.of())
            .build(),
        v(EMPTY_ARRAY, EMPTY));
  }

  @Test
  @DisplayName("§4.1 PROJ-16 AC-3: [] in a profile is EMPTY_ARRAY as before, read and built")
  void profile() {
    assertViolations(FitnessProfile.read(with(a1(), EMPTY, "[]")), v(EMPTY_ARRAY, EMPTY));
    FitnessProfile p = FitnessProfile.read(a1()).value();
    assertViolations(
        FitnessProfile.builder()
            .id(p.id())
            .version(p.version())
            .name(p.name())
            .purpose(p.purpose())
            .requirements(p.requirements())
            .requiredExtensions(List.of())
            .build(),
        v(EMPTY_ARRAY, EMPTY));
  }

  @Test
  @DisplayName("§4.1 PROJ-16 AC-4 AC-5: absent stays valid, and no model writes []")
  void absent() {
    FitnessReport r = FitnessReport.read(a2Body()).value();
    TrustPolicy p = TrustPolicy.read(a3()).value();
    EvaluationRequest q = EvaluationRequest.read(a4()).value();
    FitnessProfile f = FitnessProfile.read(a1()).value();
    assertThat(r.requiredExtensions()).isNull();
    assertThat(p.requiredExtensions()).isNull();
    assertThat(q.requiredExtensions()).isNull();
    assertThat(f.requiredExtensions()).isNull();
    for (JsonValue json : List.of(r.toJson(), p.toJson(), q.toJson(), f.toJson())) {
      assertThat(json.toString()).doesNotContain("requiredExtensions");
    }
  }

  @Test
  @DisplayName("§4.1 §2.2 PROJ-16 AC-4 EC-1: a non-empty declaration behaves as before")
  void nonEmpty() {
    assertViolations(
        FitnessReport.read(with(a2Body(), EMPTY, E4)), v(UNSUPPORTED_EXTENSION, EMPTY + "/0"));
    assertViolations(
        TrustPolicy.read(with(a3(), EMPTY, E4)), v(UNSUPPORTED_EXTENSION, EMPTY + "/0"));
    assertViolations(
        EvaluationRequest.read(with(a4(), EMPTY, E4)), v(UNSUPPORTED_EXTENSION, EMPTY + "/0"));
    assertViolations(
        FitnessProfile.read(with(a1(), EMPTY, E4)), v(UNSUPPORTED_EXTENSION, EMPTY + "/0"));
  }

  @Test
  @DisplayName("§4.1 §2.2 PROJ-16 EC-2: [] with a selection scope reports both violations")
  void emptyAndUndeclared() {
    JsonValue request = with(a4(), "/scope", "{\"kind\": \"selection\", \"selector\": 1}");
    assertViolations(
        EvaluationRequest.read(with(request, EMPTY, "[]")),
        v(UNDECLARED_EXTENSION, "/scope/kind"),
        v(EMPTY_ARRAY, EMPTY));
  }
}
