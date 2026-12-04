package org.openfitnessframework.off.core.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openfitnessframework.off.core.ViolationCode.*;
import static org.openfitnessframework.off.core.model.Fixtures.a2Body;
import static org.openfitnessframework.off.core.model.Fixtures.assertBody;
import static org.openfitnessframework.off.core.model.Fixtures.codes;
import static org.openfitnessframework.off.core.model.Fixtures.v;
import static org.openfitnessframework.off.core.model.Fixtures.with;
import static org.openfitnessframework.off.core.model.Fixtures.without;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonValue;

class FitnessReportTest {

  private static final String E1 = "\"" + Extensions.E1 + "\"";

  @Test
  @DisplayName("§6.2 AC-2: the report body is readable on its own, pointers relative to it")
  void bodyAlone() {
    Validation<FitnessReport> r = FitnessReport.read(a2Body());
    assertThat(r.violations()).isEmpty();
    assertThat(r.value().toJson()).isEqualTo(a2Body());
    assertThat(r.value().requiredExtensions()).isNull();
    assertBody(with(a2Body(), "/specVersion", "\"0.3\""), v(SPEC_VERSION_MISMATCH, "/specVersion"));
  }

  @Test
  @DisplayName("§6.2 AC-1: the report body is readable from bytes")
  void bodyBytes() {
    byte[] bytes = "{\"specVersion\": \"0.3-draft\"}".getBytes(StandardCharsets.UTF_8);
    assertThat(codes(FitnessReport.read(bytes)))
        .hasSize(7)
        .allMatch(s -> s.equals("MISSING_MEMBER "));
    assertThat(
            codes(FitnessReport.read(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, '{', '}'})))
        .containsExactly(v(INVALID_ENCODING, ""));
  }

  @Test
  @DisplayName("§6.2 AC-21: every required body member is reported when missing")
  void missing() {
    for (String name :
        List.of(
            "specVersion",
            "subject",
            "scope",
            "coverage",
            "issuedAt",
            "assessment",
            "assertions",
            "evidence")) {
      Validation<FitnessReport> r = FitnessReport.read(without(a2Body(), "/" + name));
      assertThat(codes(r)).containsExactly(v(MISSING_MEMBER, ""));
      assertThat(r.violations().get(0).message()).contains(name);
    }
  }

  @ParameterizedTest(name = "§4.1 AC-21: specVersion {0} is SPEC_VERSION_MISMATCH")
  @ValueSource(strings = {"\"0.3\"", "\"0.3-DRAFT\"", "\" 0.3-draft\""})
  void specVersion(String value) {
    assertBody(with(a2Body(), "/specVersion", value), v(SPEC_VERSION_MISMATCH, "/specVersion"));
  }

  @Test
  @DisplayName("§6.2 AC-9: wrong JSON types of body members")
  void wrongTypes() {
    assertBody(with(a2Body(), "/specVersion", "0.3"), v(WRONG_JSON_TYPE, "/specVersion"));
    assertBody(with(a2Body(), "/issuedAt", "null"), v(WRONG_JSON_TYPE, "/issuedAt"));
    assertBody(with(a2Body(), "/assertions", "{}"), v(WRONG_JSON_TYPE, "/assertions"));
    assertBody(with(a2Body(), "/evidence", "null"), v(WRONG_JSON_TYPE, "/evidence"));
    assertBody(with(a2Body(), "/subject", "\"s\""), v(WRONG_JSON_TYPE, "/subject"));
    assertBody(
        with(a2Body(), "/requiredExtensions", "null"), v(WRONG_JSON_TYPE, "/requiredExtensions"));
    assertBody(with(a2Body(), "/assertions/0", "1"), v(WRONG_JSON_TYPE, "/assertions/0"));
    assertBody(with(a2Body(), "/issuedAt", "\"2026-11-02\""), v(INVALID_TIMESTAMP, "/issuedAt"));
  }

  @Test
  @DisplayName("§6.2 AC-8: unknown members of the body are UNKNOWN_MEMBER")
  void unknown() {
    assertBody(with(a2Body(), "/name", "\"x\""), v(UNKNOWN_MEMBER, "/name"));
  }

  @Test
  @DisplayName("§6.2 AC-22: empty assertions is EMPTY_ARRAY; empty evidence is valid")
  void emptyArrays() {
    assertBody(with(a2Body(), "/assertions", "[]"), v(EMPTY_ARRAY, "/assertions"));
    JsonValue noEvidence =
        with(
            with(with(a2Body(), "/evidence", "[]"), "/assertions/0/evidence", "[]"),
            "/assertions/1/evidence",
            "[]");
    assertBody(noEvidence);
  }

  @Test
  @DisplayName("§6.2 AC-17: corrects must be HTTPS without fragment; its own id is accepted")
  void corrects() {
    assertBody(with(a2Body(), "/corrects", "\"https://validator.example/reports/2026-0042\""));
    assertBody(
        with(a2Body(), "/corrects", "\"https://validator.example/reports/1#a\""),
        v(FRAGMENT_NOT_ALLOWED, "/corrects"));
    assertBody(
        with(a2Body(), "/corrects", "\"http://validator.example/reports/1\""),
        v(HTTPS_REQUIRED, "/corrects"));
    JsonValue body = with(a2Body(), "/corrects", "\"https://validator.example/reports/1\"");
    FitnessReport r = FitnessReport.read(body).value();
    assertThat(r.corrects()).isEqualTo("https://validator.example/reports/1");
    assertThat(r.toJson()).isEqualTo(body);
  }

  @Test
  @DisplayName(
      "§6.2 AC-26 (off-specification#33): startedAt ≤ endedAt ≤ issuedAt is a rule of the body")
  void timeOrder() {
    assertBody(
        with(a2Body(), "/assessment/startedAt", "\"2026-11-03T00:00:00Z\""),
        v(VALIDITY_ORDER, "/assessment/startedAt"));
    assertBody(
        with(a2Body(), "/assessment/endedAt", "\"2026-11-02T10:00:01Z\""),
        v(VALIDITY_ORDER, "/assessment/endedAt"));
    JsonValue equal = with(a2Body(), "/assessment/endedAt", "\"2026-11-02T10:00:00Z\"");
    assertBody(with(equal, "/assessment/startedAt", "\"2026-11-02T10:00:00Z\""));
  }

  @Test
  @DisplayName("§6.3 AC-31: duplicate record IDs and evidence IDs; separate namespaces")
  void duplicateIds() {
    assertBody(
        with(a2Body(), "/assertions/1/id", "\"conformity\""),
        v(DUPLICATE_LOCAL_ID, "/assertions/1/id"));
    JsonValue evidence = with(a2Body(), "/evidence/1", Fixtures.get(a2Body(), "/evidence/0"));
    assertBody(evidence, v(DUPLICATE_LOCAL_ID, "/evidence/1/id"));
    // EC-12: evidence ID equal to a record ID
    assertBody(
        with(
            with(
                with(a2Body(), "/evidence/0/id", "\"conformity\""),
                "/assertions/0/evidence/0",
                "\"conformity\""),
            "/assertions/1/evidence/0",
            "\"conformity\""));
  }

  @Test
  @DisplayName("§6.3 AC-32: unresolved evidence reference and an ID listed twice in a record")
  void evidenceRefs() {
    assertBody(
        with(a2Body(), "/assertions/0/evidence/0", "\"missing\""),
        v(UNRESOLVED_EVIDENCE_REF, "/assertions/0/evidence/0"));
    assertBody(
        with(a2Body(), "/assertions/0/evidence/1", "\"log\""),
        v(DUPLICATE_LOCAL_ID, "/assertions/0/evidence/1"));
    assertBody(
        with(a2Body(), "/assertions/0/evidence/0", "\"1log\""),
        v(INVALID_LOCAL_ID, "/assertions/0/evidence/0"),
        v(UNRESOLVED_EVIDENCE_REF, "/assertions/0/evidence/0"));
  }

  @Test
  @DisplayName("§6.4 EC-11: an evidence item no record references is valid")
  void unreferencedEvidence() {
    JsonValue extra = with(Fixtures.get(a2Body(), "/evidence/0"), "/id", "\"other\"");
    assertBody(with(a2Body(), "/evidence/1", extra));
  }

  @Test
  @DisplayName(
      "§4.1 PROJ-16 AC-1 (supersedes AC-34): requiredExtensions absent is accepted, [] is not")
  void noExtensions() {
    FitnessReport r = FitnessReport.read(a2Body()).value();
    assertThat(r.requiredExtensions()).isNull();
    assertThat(r.toJson().members()).doesNotContainKey("requiredExtensions");
    assertBody(with(a2Body(), "/requiredExtensions", "[]"), v(EMPTY_ARRAY, "/requiredExtensions"));
  }

  @Test
  @DisplayName("§2.2 AC-35: each declared extension is UNSUPPORTED_EXTENSION; URI and uniqueness")
  void declaredExtensions() {
    assertBody(
        with(a2Body(), "/requiredExtensions", "[" + E1 + ", \"" + Extensions.E2 + "\"]"),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/0"),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/1"));
    assertBody(
        with(a2Body(), "/requiredExtensions", "[\"E1\"]"),
        v(INVALID_URI, "/requiredExtensions/0"),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/0"));
    assertBody(
        with(a2Body(), "/requiredExtensions", "[" + E1 + ", " + E1 + "]"),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/0"),
        v(DUPLICATE_EXTENSION, "/requiredExtensions/1"),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/1"));
    assertBody(
        with(a2Body(), "/requiredExtensions", "[1]"),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/0"),
        v(WRONG_JSON_TYPE, "/requiredExtensions/0"));
  }

  @Test
  @DisplayName(
      "§4.5.1 / §2.2 AC-36: declared selection scope and sampled coverage are not validated")
  void declaredE1Fields() {
    JsonValue body = with(a2Body(), "/requiredExtensions", "[" + E1 + "]");
    body = with(body, "/scope", "{\"kind\": \"selection\", \"selector\": 5}");
    body = with(body, "/coverage", "{\"kind\": \"sampled\"}");
    assertBody(body, v(UNSUPPORTED_EXTENSION, "/requiredExtensions/0"));
  }

  @Test
  @DisplayName("§4.5.1 / §2.2 AC-37: selection scope and sampled coverage without declaration")
  void undeclaredE1Fields() {
    JsonValue body = with(a2Body(), "/scope", "{\"kind\": \"selection\", \"selector\": {}}");
    body = with(body, "/coverage", "{\"kind\": \"sampled\", \"samplingPlan\": 1}");
    assertBody(
        body, v(UNDECLARED_EXTENSION, "/scope/kind"), v(UNDECLARED_EXTENSION, "/coverage/kind"));
    // declaring a different extension is not enough
    assertBody(
        with(
            with(a2Body(), "/requiredExtensions", "[\"" + Extensions.E4 + "\"]"),
            "/scope/kind",
            "\"selection\""),
        v(UNDECLARED_EXTENSION, "/scope/kind"),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/0"));
  }

  @Test
  @DisplayName("§6.2 AC-3: the builder runs the reading checks, including cross-checks")
  void builder() {
    FitnessReport a2 = FitnessReport.read(a2Body()).value();
    FitnessReport.Builder b =
        FitnessReport.builder()
            .subject(a2.subject())
            .scope(a2.scope())
            .coverage(a2.coverage())
            .issuedAt(a2.issuedAt())
            .assessment(a2.assessment())
            .assertions(a2.assertions())
            .evidence(a2.evidence());
    assertThat(b.build().value()).isEqualTo(a2);
    assertThat(b.build().value().toJson()).isEqualTo(a2Body());

    Validation<FitnessReport> bad =
        b.evidence(List.of())
            .assertions(List.of())
            .requiredExtensions(List.of(Extensions.E1))
            .corrects("https://x.example/r#1")
            .build();
    assertThat(codes(bad))
        .containsExactly(
            v(EMPTY_ARRAY, "/assertions"),
            v(UNSUPPORTED_EXTENSION, "/requiredExtensions/0"),
            v(FRAGMENT_NOT_ALLOWED, "/corrects"));
    Validation<FitnessReport> unresolved =
        FitnessReport.builder()
            .subject(a2.subject())
            .scope(Scope.WHOLE)
            .coverage(Coverage.COMPLETE)
            .issuedAt(a2.issuedAt())
            .assessment(a2.assessment())
            .assertions(a2.assertions())
            .evidence(List.of())
            .build();
    assertThat(codes(unresolved))
        .containsExactly(
            v(UNRESOLVED_EVIDENCE_REF, "/assertions/0/evidence/0"),
            v(UNRESOLVED_EVIDENCE_REF, "/assertions/1/evidence/0"));
  }

  @Test
  @DisplayName("§6.2 AC-39: the model is immutable")
  void immutable() {
    FitnessReport r = FitnessReport.read(a2Body()).value();
    assertThatThrownBy(() -> r.assertions().clear())
        .isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> r.evidence().clear())
        .isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> r.assertions().get(0).evidence().clear())
        .isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> r.assessment().tools().clear())
        .isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> r.assertions().get(0).parameters().members().clear())
        .isInstanceOf(UnsupportedOperationException.class);
    List<EvidenceItem> evidence = new java.util.ArrayList<>(r.evidence());
    FitnessReport copy =
        new FitnessReport(
            r.subject(),
            r.scope(),
            r.coverage(),
            r.issuedAt(),
            r.assessment(),
            r.assertions(),
            evidence,
            null,
            null);
    evidence.clear();
    assertThat(copy.evidence()).isEqualTo(r.evidence());
    assertThatThrownBy(() ->
            new FitnessReport(
                r.subject(),
                r.scope(),
                r.coverage(),
                r.issuedAt(),
                r.assessment(),
                List.of(),
                r.evidence(),
                null,
                null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("EMPTY_ARRAY");
  }

  @Test
  @DisplayName("§6.2 AC-5: array indexes are ordered numerically, escaped names by position")
  void documentOrder() {
    JsonValue body = a2Body();
    JsonValue record = Fixtures.get(body, "/assertions/0");
    for (int i = 0; i < 12; i++) {
      body = with(body, "/assertions/" + i, with(record, "/id", "\"r" + i + "\""));
    }
    body = with(body, "/assertions/10/kind", "\"x\"");
    body = with(body, "/assertions/2/kind", "\"x\"");
    body = with(body, "/assertions/1/parameters", "{\"z\": 1.5, \"a/b~c\": 2.5}");
    assertBody(
        body,
        v(NOT_AN_INTEGER, "/assertions/1/parameters/z"),
        v(NOT_AN_INTEGER, "/assertions/1/parameters/a~1b~0c"),
        v(INVALID_ENUM_VALUE, "/assertions/2/kind"),
        v(INVALID_ENUM_VALUE, "/assertions/10/kind"));
  }
}
