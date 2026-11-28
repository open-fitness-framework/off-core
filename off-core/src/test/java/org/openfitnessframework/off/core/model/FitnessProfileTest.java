package org.openfitnessframework.off.core.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openfitnessframework.off.core.ViolationCode.*;
import static org.openfitnessframework.off.core.model.Fixtures.a1;
import static org.openfitnessframework.off.core.model.Fixtures.assertViolations;
import static org.openfitnessframework.off.core.model.Fixtures.bytes;
import static org.openfitnessframework.off.core.model.Fixtures.json;
import static org.openfitnessframework.off.core.model.Fixtures.v;
import static org.openfitnessframework.off.core.model.Fixtures.with;
import static org.openfitnessframework.off.core.model.Fixtures.without;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.value.ComparisonOperator;
import org.openfitnessframework.off.core.value.TypedValue;
import org.openfitnessframework.off.core.value.ValueType;

class FitnessProfileTest {

  private static final String R0 = "/requirements/0";
  private static final String EVIDENCE = "/requirements/1/evidence";
  private static final String DEF =
      "{\"id\": \"https://defs.example.org/d\", \"digest\": {\"algorithm\": \"sha-256\","
          + " \"value\": \"5be516a6a8c62a9050c1df907e0a77f6558cf4ffc28638014cb3568a15490440\"}}";
  private static final String DEF_REORDERED =
      "{\"digest\": {\"value\": \"5be516a6a8c62a9050c1df907e0a77f6558cf4ffc28638014cb3568a15490440\","
          + " \"algorithm\": \"sha-256\"}, \"id\": \"https://defs.example.org/d\"}";

  private static void assertProfile(JsonValue profile, String... expected) {
    assertViolations(FitnessProfile.read(profile), expected);
  }

  private static String ext(String... ids) {
    StringBuilder b = new StringBuilder("[");
    for (int i = 0; i < ids.length; i++) {
      b.append(i == 0 ? "" : ", ").append('"').append(ids[i]).append('"');
    }
    return b.append(']').toString();
  }

  @Test
  @DisplayName("§5 / Appendix A.1 AC-40 AC-3: A.1 is valid and converts back to the identical tree")
  void appendixA1() {
    Validation<FitnessProfile> r = FitnessProfile.read(a1());
    assertThat(r.violations()).isEmpty();
    FitnessProfile p = r.value();
    assertThat(p.toJson()).isEqualTo(a1());
    assertThat(p.requirements()).hasSize(2);
    assertThat(p.requirements().get(0).condition().operator()).isEqualTo(ComparisonOperator.EQ);
    assertThat(p.requirements().get(1).evidence()).isNotNull();
    EvidenceConstraints e = Objects.requireNonNull(p.requirements().get(1).evidence());
    assertThat(e.maxAssessmentAgeSeconds()).isEqualTo(31536000L);
    // AC-3: no defaults are filled in
    assertThat(e.allowedCoverage()).isNull();
    assertThat(e.evidenceAccess()).isNull();
    assertThat(e.toJson().members()).containsOnlyKeys("maxAssessmentAgeSeconds");
    assertThat(p.requiredExtensions()).isNull();
    assertThat(p.classification()).isNull();
  }

  @Test
  @DisplayName("§5.1 AC-1: a profile is read from bytes; invalid bytes give reader violations")
  void fromBytes() {
    assertThat(FitnessProfile.read(bytes("/spec/a1-profile.json")).value().toJson())
        .isEqualTo(a1());
    assertViolations(FitnessProfile.read("{".getBytes(StandardCharsets.UTF_8)), v(JSON_SYNTAX, ""));
    assertViolations(FitnessProfile.read(json("[]")), v(WRONG_JSON_TYPE, ""));
  }

  @Test
  @DisplayName("§5.1 AC-2: the builder gives the same object and the same violations as reading")
  void builder() {
    FitnessProfile p = FitnessProfile.read(a1()).value();
    Validation<FitnessProfile> built =
        FitnessProfile.builder()
            .id(p.id())
            .version(p.version())
            .name(p.name())
            .purpose(p.purpose())
            .requirements(p.requirements())
            .requiredExtensions(null)
            .classification(null)
            .build();
    assertThat(built.value()).isEqualTo(p);
    assertThat(built.value().toJson()).isEqualTo(a1());
    assertViolations(
        FitnessProfile.builder().build(),
        v(MISSING_MEMBER, ""),
        v(MISSING_MEMBER, ""),
        v(MISSING_MEMBER, ""),
        v(MISSING_MEMBER, ""),
        v(MISSING_MEMBER, ""));
    assertViolations(
        FitnessProfile.builder()
            .id("relative")
            .version("")
            .name("n")
            .purpose(p.purpose())
            .requirements(List.of())
            .build(),
        v(INVALID_URI, "/id"),
        v(INVALID_VALUE, "/version"),
        v(EMPTY_ARRAY, "/requirements"));
    assertThatThrownBy(() ->
            new FitnessProfile("relative", "1", "n", p.purpose(), p.requirements(), null, null))
        .isInstanceOf(IllegalArgumentException.class);
    Requirement req = p.requirements().get(1);
    assertThat(
            Requirement.builder()
                .id(req.id())
                .description(req.description())
                .statement(req.statement())
                .condition(req.condition())
                .evidence(req.evidence())
                .build()
                .value())
        .isEqualTo(req);
    assertThat(Requirement.read(req.toJson()).value()).isEqualTo(req);
    EvidenceConstraints e = Objects.requireNonNull(req.evidence());
    assertThat(
            EvidenceConstraints.builder()
                .allowedIssuers(List.of("https://validator.example/issuer"))
                .allowedMethods(List.of(req.statement().definition()))
                .maxAssessmentAgeSeconds(60L)
                .allowedCoverage(List.of(CoverageKind.COMPLETE))
                .evidenceAccess(EvidenceAccess.SUMMARY)
                .build()
                .value()
                .toJson()
                .members())
        .containsOnlyKeys(
            "allowedIssuers",
            "allowedMethods",
            "maxAssessmentAgeSeconds",
            "allowedCoverage",
            "evidenceAccess");
    assertThat(EvidenceConstraints.read(e.toJson()).value()).isEqualTo(e);
    assertThat(Purpose.of(p.purpose().id(), p.purpose().description()).value())
        .isEqualTo(p.purpose());
    assertThat(Purpose.read(p.purpose().toJson()).value()).isEqualTo(p.purpose());
    Statement s = req.statement();
    assertThat(Statement.of(s.definition(), s.parameters()).value()).isEqualTo(s);
    assertThat(Statement.read(s.toJson()).value()).isEqualTo(s);
    Condition c = req.condition();
    assertThat(Condition.of(c.operator(), c.expected()).value()).isEqualTo(c);
    assertThat(Condition.read(c.toJson()).value()).isEqualTo(c);
    assertViolations(
        Condition.of(ComparisonOperator.LT, new TypedValue(ValueType.BOOLEAN, "true", null)),
        v(OPERATOR_NOT_ALLOWED, "/operator"));
  }

  @Test
  @DisplayName("§5.1 AC-5: specVersion and type are exact; another type is INVALID_ENUM_VALUE")
  void header() {
    assertProfile(with(a1(), "/specVersion", "\"0.3\""), v(SPEC_VERSION_MISMATCH, "/specVersion"));
    assertProfile(with(a1(), "/type", "\"TrustPolicy\""), v(INVALID_ENUM_VALUE, "/type"));
    assertProfile(with(a1(), "/type", "\"fitnessProfile\""), v(INVALID_ENUM_VALUE, "/type"));
    assertProfile(with(a1(), "/type", "[\"FitnessProfile\"]"), v(WRONG_JSON_TYPE, "/type"));
    assertProfile(without(a1(), "/type"), v(MISSING_MEMBER, ""));
  }

  @Test
  @DisplayName("§5.1 AC-9: id, version, name and purpose")
  void profileMembers() {
    assertProfile(with(a1(), "/id", "\"profiles/x\""), v(INVALID_URI, "/id"));
    assertProfile(with(a1(), "/version", "\"\""), v(INVALID_VALUE, "/version"));
    assertProfile(with(a1(), "/name", "\"\""), v(INVALID_VALUE, "/name"));
    assertProfile(with(a1(), "/name", "null"), v(WRONG_JSON_TYPE, "/name"));
    assertProfile(without(a1(), "/purpose/description"), v(MISSING_MEMBER, "/purpose"));
    assertProfile(with(a1(), "/purpose/id", "\"3d\""), v(INVALID_URI, "/purpose/id"));
    assertProfile(with(a1(), "/purpose/label", "\"x\""), v(UNKNOWN_MEMBER, "/purpose/label"));
    assertProfile(with(a1(), "/purpose", "\"p\""), v(WRONG_JSON_TYPE, "/purpose"));
    assertProfile(with(a1(), "/extra", "1"), v(UNKNOWN_MEMBER, "/extra"));
    assertProfile(with(a1(), "/purpose/description", "\"\""));
  }

  @Test
  @DisplayName(
      "§5.4 EC-1: empty requirements and duplicate requirement IDs make the profile invalid")
  void requirementsArray() {
    assertProfile(with(a1(), "/requirements", "[]"), v(EMPTY_ARRAY, "/requirements"));
    assertProfile(
        with(a1(), "/requirements/1/id", "\"schema\""),
        v(DUPLICATE_LOCAL_ID, "/requirements/1/id"));
    assertProfile(with(a1(), "/requirements", "{}"), v(WRONG_JSON_TYPE, "/requirements"));
    assertProfile(with(a1(), "/requirements/1", "1"), v(WRONG_JSON_TYPE, "/requirements/1"));
  }

  @Test
  @DisplayName("§5.1 AC-10: classification is any JSON object with integer-only numbers")
  void classification() {
    JsonValue p =
        with(
            a1(),
            "/classification",
            "{\"dimension\": \"http://www.w3.org/ns/dqv#completeness\", \"n\": 5,"
                + " \"nested\": {\"a\": [1, true, null]}}");
    Validation<FitnessProfile> r = FitnessProfile.read(p);
    assertThat(r.violations()).isEmpty();
    assertThat(r.value().toJson()).isEqualTo(p);
    assertProfile(with(a1(), "/classification", "\"x\""), v(WRONG_JSON_TYPE, "/classification"));
    assertProfile(with(a1(), "/classification", "[]"), v(WRONG_JSON_TYPE, "/classification"));
    assertProfile(
        with(a1(), "/classification", "{\"n\": 1.5}"), v(NOT_AN_INTEGER, "/classification/n"));
  }

  @Test
  @DisplayName("§5.2 AC-11: requirement members, statement and condition")
  void requirementMembers() {
    assertProfile(without(a1(), R0 + "/condition"), v(MISSING_MEMBER, R0));
    assertProfile(without(a1(), R0 + "/description"), v(MISSING_MEMBER, R0));
    assertProfile(with(a1(), R0 + "/weight", "1"), v(UNKNOWN_MEMBER, R0 + "/weight"));
    assertProfile(with(a1(), R0 + "/id", "\"1schema\""), v(INVALID_LOCAL_ID, R0 + "/id"));
    assertProfile(with(a1(), R0 + "/description", "1"), v(WRONG_JSON_TYPE, R0 + "/description"));
    assertProfile(
        with(a1(), R0 + "/statement/extra", "{}"), v(UNKNOWN_MEMBER, R0 + "/statement/extra"));
    assertProfile(
        without(a1(), R0 + "/statement/parameters"), v(MISSING_MEMBER, R0 + "/statement"));
    assertProfile(
        with(a1(), R0 + "/statement/parameters", "\"x\""),
        v(WRONG_JSON_TYPE, R0 + "/statement/parameters"));
    assertProfile(
        with(a1(), R0 + "/statement/parameters", "{\"limit\": 1.0}"),
        v(NOT_AN_INTEGER, R0 + "/statement/parameters/limit"));
    assertProfile(
        with(a1(), R0 + "/statement/definition/id", "\"d\""),
        v(INVALID_URI, R0 + "/statement/definition/id"));
    assertProfile(
        with(a1(), R0 + "/condition/operator", "\"ge\""),
        v(INVALID_ENUM_VALUE, R0 + "/condition/operator"));
    assertProfile(
        with(a1(), R0 + "/condition/expected", "true"),
        v(WRONG_JSON_TYPE, R0 + "/condition/expected"));
    assertProfile(
        with(a1(), R0 + "/condition/expected", "{\"type\": \"boolean\"}"),
        v(INVALID_TYPED_VALUE, R0 + "/condition/expected"));
    assertProfile(
        with(a1(), R0 + "/condition/negate", "true"), v(UNKNOWN_MEMBER, R0 + "/condition/negate"));
    assertProfile(without(a1(), R0 + "/condition/expected"), v(MISSING_MEMBER, R0 + "/condition"));
  }

  @ParameterizedTest(name = "§5.2 AC-12: operator {0} is not allowed for boolean, string and iri")
  @ValueSource(strings = {"lt", "lte", "gt", "gte"})
  void operatorNotAllowed(String operator) {
    for (String expected :
        List.of(
            "{\"type\": \"boolean\", \"value\": true}",
            "{\"type\": \"string\", \"value\": \"a\"}",
            "{\"type\": \"iri\", \"value\": \"https://a.example\"}")) {
      JsonValue p = with(a1(), R0 + "/condition/operator", "\"" + operator + "\"");
      assertProfile(
          with(p, R0 + "/condition/expected", expected),
          v(OPERATOR_NOT_ALLOWED, R0 + "/condition/operator"));
    }
  }

  @Test
  @DisplayName("§5.2 EC-2 AC-12: ne with boolean, and every operator with numbers, are valid")
  void operatorAllowed() {
    assertProfile(
        with(
            a1(),
            R0 + "/condition",
            "{\"operator\": \"ne\", \"expected\": {\"type\": \"boolean\", \"value\": false}}"));
    for (String op : List.of("eq", "ne", "lt", "lte", "gt", "gte")) {
      assertProfile(with(a1(), "/requirements/1/condition/operator", "\"" + op + "\""));
    }
  }

  @Test
  @DisplayName("§5.3 AC-13 EC-3 EC-4: evidence constraints")
  void evidence() {
    assertProfile(with(a1(), EVIDENCE, "{}"));
    JsonValue emptyCoverage = with(a1(), EVIDENCE + "/allowedCoverage", "[]");
    assertProfile(emptyCoverage);
    assertThat(FitnessProfile.read(emptyCoverage).value().toJson()).isEqualTo(emptyCoverage);
    JsonValue all =
        with(
            a1(),
            EVIDENCE,
            "{\"allowedIssuers\": [\"https://validator.example/issuer\"], \"allowedMethods\": ["
                + DEF
                + "], \"maxAssessmentAgeSeconds\": 0, \"allowedCoverage\": [\"complete\"],"
                + " \"evidenceAccess\": \"summary\"}");
    assertProfile(all);
    assertThat(FitnessProfile.read(all).value().toJson()).isEqualTo(all);
    assertProfile(with(a1(), EVIDENCE, "[]"), v(WRONG_JSON_TYPE, EVIDENCE));
    assertProfile(
        with(a1(), EVIDENCE + "/allowedIssuers", "[]"),
        v(EMPTY_ARRAY, EVIDENCE + "/allowedIssuers"));
    assertProfile(
        with(a1(), EVIDENCE + "/allowedIssuers", "[\"http://validator.example\"]"),
        v(HTTPS_REQUIRED, EVIDENCE + "/allowedIssuers/0"));
    assertProfile(
        with(a1(), EVIDENCE + "/allowedIssuers", "[1]"),
        v(WRONG_JSON_TYPE, EVIDENCE + "/allowedIssuers/0"));
    assertProfile(
        with(a1(), EVIDENCE + "/allowedIssuers", "[\"https://a.example\", \"https://a.example\"]"),
        v(DUPLICATE_ENTRY, EVIDENCE + "/allowedIssuers/1"));
    assertProfile(
        with(a1(), EVIDENCE + "/allowedMethods", "[]"),
        v(EMPTY_ARRAY, EVIDENCE + "/allowedMethods"));
    assertProfile(
        with(a1(), EVIDENCE + "/allowedMethods", "[" + DEF + ", " + DEF_REORDERED + "]"),
        v(DUPLICATE_ENTRY, EVIDENCE + "/allowedMethods/1"));
    assertProfile(
        with(a1(), EVIDENCE + "/maxAssessmentAgeSeconds", "-1"),
        v(INVALID_DURATION, EVIDENCE + "/maxAssessmentAgeSeconds"));
    assertProfile(
        with(a1(), EVIDENCE + "/maxAssessmentAgeSeconds", "1.5"),
        v(INVALID_DURATION, EVIDENCE + "/maxAssessmentAgeSeconds"));
    assertProfile(
        with(a1(), EVIDENCE + "/maxAssessmentAgeSeconds", "\"60\""),
        v(WRONG_JSON_TYPE, EVIDENCE + "/maxAssessmentAgeSeconds"));
    assertProfile(
        with(a1(), EVIDENCE + "/allowedCoverage", "[\"complete\", \"complete\"]"),
        v(DUPLICATE_ENTRY, EVIDENCE + "/allowedCoverage/1"));
    assertProfile(
        with(a1(), EVIDENCE + "/allowedCoverage", "[\"partial\"]"),
        v(INVALID_ENUM_VALUE, EVIDENCE + "/allowedCoverage/0"));
    assertProfile(
        with(a1(), EVIDENCE + "/allowedCoverage", "\"complete\""),
        v(WRONG_JSON_TYPE, EVIDENCE + "/allowedCoverage"));
    assertProfile(
        with(a1(), EVIDENCE + "/evidenceAccess", "\"full\""),
        v(INVALID_ENUM_VALUE, EVIDENCE + "/evidenceAccess"));
    assertProfile(
        with(a1(), EVIDENCE + "/allowedSubjects", "[]"),
        v(UNKNOWN_MEMBER, EVIDENCE + "/allowedSubjects"));
  }

  @Test
  @DisplayName("§5.1 §4.1 AC-14 EC-15 AC-6: requiredExtensions in a profile")
  void requiredExtensions() {
    assertProfile(with(a1(), "/requiredExtensions", "[]"), v(EMPTY_ARRAY, "/requiredExtensions"));
    assertProfile(
        with(a1(), "/requiredExtensions", ext(Extensions.E1)),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/0"));
    assertProfile(
        with(a1(), "/requiredExtensions", ext(Extensions.E1, Extensions.E1)),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/0"),
        v(DUPLICATE_ENTRY, "/requiredExtensions/1"),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/1"));
    assertProfile(
        with(a1(), "/requiredExtensions", "[\"E1\", 5]"),
        v(INVALID_URI, "/requiredExtensions/0"),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/0"),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/1"),
        v(WRONG_JSON_TYPE, "/requiredExtensions/1"));
    assertProfile(
        with(a1(), "/requiredExtensions", "{}"), v(WRONG_JSON_TYPE, "/requiredExtensions"));
  }

  @Test
  @DisplayName("§2.2 §5.4.1 AC-37 AC-38: acceptance and advisory need E3")
  void composition() {
    JsonValue p = with(a1(), "/acceptance", "{\"allOf\": 7}");
    p = with(p, "/advisory", "[\"nonexistent\"]");
    assertProfile(p, v(UNDECLARED_EXTENSION, "/acceptance"), v(UNDECLARED_EXTENSION, "/advisory"));
    assertProfile(
        with(p, "/requiredExtensions", ext(Extensions.E3)),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/0"));
  }

  @Test
  @DisplayName("§2.2 §4.5.1 §5.3.1 AC-37 AC-38: sampled coverage needs E1, retrievable needs E2")
  void evidenceExtensions() {
    JsonValue p = with(a1(), EVIDENCE + "/allowedCoverage", "[\"complete\", \"sampled\"]");
    p = with(p, EVIDENCE + "/evidenceAccess", "\"retrievable\"");
    assertProfile(
        p,
        v(UNDECLARED_EXTENSION, EVIDENCE + "/allowedCoverage/1"),
        v(UNDECLARED_EXTENSION, EVIDENCE + "/evidenceAccess"));
    assertProfile(
        with(p, "/requiredExtensions", ext(Extensions.E1)),
        v(UNDECLARED_EXTENSION, EVIDENCE + "/evidenceAccess"),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/0"));
    assertProfile(
        with(p, "/requiredExtensions", ext(Extensions.E1, Extensions.E2)),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/0"),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/1"));
    // read on its own, the requirement and the constraints have no declarations
    JsonObject requirement = (JsonObject) Fixtures.get(p, "/requirements/1");
    assertViolations(
        Requirement.read(requirement),
        v(UNDECLARED_EXTENSION, "/evidence/allowedCoverage/1"),
        v(UNDECLARED_EXTENSION, "/evidence/evidenceAccess"));
    assertViolations(
        EvidenceConstraints.read(Fixtures.get(p, EVIDENCE)),
        v(UNDECLARED_EXTENSION, "/allowedCoverage/1"),
        v(UNDECLARED_EXTENSION, "/evidenceAccess"));
  }

  @Test
  @DisplayName("§5 AC-8: violations are ordered by document position, then by code")
  void order() {
    JsonValue p = with(a1(), "/requirements/1/condition/operator", "\"x\"");
    p = with(p, "/name", "\"\"");
    p = with(p, R0 + "/id", "\"1\"");
    p = with(p, "/specVersion", "\"0.2\"");
    assertProfile(
        p,
        v(SPEC_VERSION_MISMATCH, "/specVersion"),
        v(INVALID_VALUE, "/name"),
        v(INVALID_LOCAL_ID, R0 + "/id"),
        v(INVALID_ENUM_VALUE, "/requirements/1/condition/operator"));
    assertThat(FitnessProfile.read(p)).isEqualTo(FitnessProfile.read(p));
  }
}
