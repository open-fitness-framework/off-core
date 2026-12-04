package org.openfitnessframework.off.core.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openfitnessframework.off.core.ViolationCode.*;
import static org.openfitnessframework.off.core.model.Fixtures.a4;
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
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonValue;

class EvaluationRequestTest {

  private static void assertRequest(JsonValue request, String... expected) {
    assertViolations(EvaluationRequest.read(request), expected);
  }

  private static String ext(String... ids) {
    return "[\"" + String.join("\", \"", ids) + "\"]";
  }

  @Test
  @DisplayName("§9 / Appendix A.4 AC-40 AC-3: A.4 is valid and converts back to the identical tree")
  void appendixA4() {
    Validation<EvaluationRequest> r = EvaluationRequest.read(a4());
    assertThat(r.violations()).isEmpty();
    EvaluationRequest q = r.value();
    assertThat(q.toJson()).isEqualTo(a4());
    assertThat(q.evaluatedAt()).isEqualTo(Instant.parse("2026-11-28T12:00:00Z"));
    assertThat(q.scope()).isEqualTo(Scope.WHOLE);
    assertThat(q.reportResources()).hasSize(1);
    assertThat(q.requiredExtensions()).isNull();
    assertThat(EvaluationRequest.read(bytes("/spec/a4-request.json")).value()).isEqualTo(q);
  }

  @Test
  @DisplayName("§9 AC-2: the builder gives the same object and the same violations as reading")
  void builder() {
    EvaluationRequest q = EvaluationRequest.read(a4()).value();
    Validation<EvaluationRequest> built =
        EvaluationRequest.builder()
            .id(q.id())
            .subject(q.subject())
            .scope(q.scope())
            .purpose(q.purpose())
            .profile(q.profile())
            .trustPolicy(q.trustPolicy())
            .evaluatedAt(q.evaluatedAt())
            .reportResources(q.reportResources())
            .requiredExtensions(null)
            .build();
    assertThat(built.value()).isEqualTo(q);
    assertViolations(
        EvaluationRequest.builder()
            .id(q.id())
            .subject(q.subject())
            .scope(q.scope())
            .purpose(q.purpose())
            .profile(q.profile())
            .trustPolicy(q.trustPolicy())
            .evaluatedAt(Instant.parse("2026-11-28T12:00:00.5Z"))
            .reportResources(List.of())
            .build(),
        v(INVALID_TIMESTAMP, "/evaluatedAt"));
    assertThatThrownBy(() ->
            new EvaluationRequest(
                q.id(),
                q.subject(),
                q.scope(),
                "purpose",
                q.profile(),
                q.trustPolicy(),
                q.evaluatedAt(),
                q.reportResources(),
                null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("§9 (off-specification#29): reportResources with the same id need the same digest")
  void reportResourceDigests() {
    JsonValue ref = get(a4(), "/reportResources/0");
    JsonValue twice = with(a4(), "/reportResources/1", ref);
    assertRequest(twice);
    JsonValue other =
        with(
            twice,
            "/reportResources/1/digest/value",
            "\"0000000000000000000000000000000000000000000000000000000000000000\"");
    assertRequest(other, v(INVALID_VALUE, "/reportResources/1"));
  }

  @Test
  @DisplayName("§9 AC-5 AC-27: header and request members")
  void members() {
    assertRequest(with(a4(), "/type", "\"EvaluationRequests\""), v(INVALID_ENUM_VALUE, "/type"));
    assertRequest(with(a4(), "/id", "\"evaluations/1\""), v(INVALID_URI, "/id"));
    assertRequest(with(a4(), "/purpose", "\"3d-city-model\""), v(INVALID_URI, "/purpose"));
    assertRequest(
        with(a4(), "/evaluatedAt", "\"2026-11-28T12:00:00+01:00\""),
        v(INVALID_TIMESTAMP, "/evaluatedAt"));
    assertRequest(with(a4(), "/evaluatedAt", "0"), v(WRONG_JSON_TYPE, "/evaluatedAt"));
    assertRequest(without(a4(), "/subject/digestKind"), v(MISSING_MEMBER, "/subject"));
    assertRequest(with(a4(), "/scope/kind", "\"part\""), v(INVALID_ENUM_VALUE, "/scope/kind"));
    assertRequest(
        with(a4(), "/profile/digest/value", "\"AB\""), v(INVALID_DIGEST, "/profile/digest/value"));
    assertRequest(without(a4(), "/trustPolicy"), v(MISSING_MEMBER, ""));
    assertRequest(with(a4(), "/reportResources", "{}"), v(WRONG_JSON_TYPE, "/reportResources"));
    assertRequest(
        with(a4(), "/reportResources/0/id", "\"r\""), v(INVALID_URI, "/reportResources/0/id"));
    assertRequest(without(a4(), "/reportResources"), v(MISSING_MEMBER, ""));
  }

  @Test
  @DisplayName("§9 §11 EC-11 AC-28: reportResources may be empty and may contain duplicates")
  void reportResources() {
    assertRequest(with(a4(), "/reportResources", "[]"));
    JsonValue twice = with(a4(), "/reportResources/1", get(a4(), "/reportResources/0"));
    assertRequest(twice);
    assertThat(EvaluationRequest.read(twice).value().reportResources()).hasSize(2);
  }

  @Test
  @DisplayName("§9 §4.5 AC-29: a request carries no coverage")
  void coverage() {
    assertRequest(
        with(a4(), "/coverage", "{\"kind\": \"complete\"}"), v(UNKNOWN_MEMBER, "/coverage"));
  }

  @Test
  @DisplayName("§2.2 §4.5.1 §9.1 AC-37 AC-38: selection scope needs E1, verificationResources E5")
  void extensions() {
    JsonValue selection = with(a4(), "/scope", "{\"kind\": \"selection\", \"selector\": 1}");
    assertRequest(selection, v(UNDECLARED_EXTENSION, "/scope/kind"));
    assertRequest(
        with(selection, "/requiredExtensions", ext(Extensions.E1)),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/0"));
    JsonValue replay = with(a4(), "/verificationResources", "[{\"role\": 1}]");
    assertRequest(replay, v(UNDECLARED_EXTENSION, "/verificationResources"));
    assertRequest(
        with(replay, "/requiredExtensions", ext(Extensions.E5)),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/0"));
    assertRequest(with(a4(), "/requiredExtensions", "[]"), v(EMPTY_ARRAY, "/requiredExtensions"));
    assertRequest(
        with(a4(), "/requiredExtensions", ext(Extensions.E5, Extensions.E5)),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/0"),
        v(DUPLICATE_ENTRY, "/requiredExtensions/1"),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/1"));
  }
}
