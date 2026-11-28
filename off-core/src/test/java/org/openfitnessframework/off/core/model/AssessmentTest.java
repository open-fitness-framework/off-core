package org.openfitnessframework.off.core.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.ViolationCode.*;
import static org.openfitnessframework.off.core.model.Fixtures.a2Body;
import static org.openfitnessframework.off.core.model.Fixtures.codes;
import static org.openfitnessframework.off.core.model.Fixtures.v;
import static org.openfitnessframework.off.core.model.Fixtures.with;
import static org.openfitnessframework.off.core.model.Fixtures.without;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.json.JsonValue;

class AssessmentTest {

  private static JsonValue assessment() {
    return Fixtures.get(a2Body(), "/assessment");
  }

  private static void assertAssessment(JsonValue a, String... expected) {
    assertThat(codes(Assessment.read(a))).containsExactly(expected);
  }

  @Test
  @DisplayName("§6.2 AC-23: the A.2 assessment is valid; optional members round-trip")
  void valid() {
    assertAssessment(assessment());
    JsonValue full =
        with(
            with(assessment(), "/startedAt", "\"2026-11-02T09:00:00Z\""),
            "/configuration",
            Fixtures.get(assessment(), "/method"));
    Assessment a = Assessment.read(full).value();
    assertThat(a.startedAt()).isEqualTo(Instant.parse("2026-11-02T09:00:00Z"));
    assertThat(a.configuration()).isEqualTo(a.method());
    assertThat(a.toJson()).isEqualTo(full);
  }

  @Test
  @DisplayName("§6.2 AC-7 AC-23: required assessment members and formats")
  void members() {
    for (String name : List.of("id", "operator", "mode", "method", "endedAt", "tools")) {
      assertAssessment(without(assessment(), "/" + name), v(MISSING_MEMBER, ""));
    }
    assertAssessment(with(assessment(), "/id", "\"run-1\""), v(INVALID_URI, "/id"));
    assertAssessment(with(assessment(), "/operator", "null"), v(WRONG_JSON_TYPE, "/operator"));
    assertAssessment(
        with(assessment(), "/endedAt", "\"2026-11-02T24:00:00Z\""),
        v(INVALID_TIMESTAMP, "/endedAt"));
    assertAssessment(with(assessment(), "/startedAt", "null"), v(WRONG_JSON_TYPE, "/startedAt"));
    assertAssessment(with(assessment(), "/tools", "{}"), v(WRONG_JSON_TYPE, "/tools"));
    assertAssessment(with(assessment(), "/method", "\"m\""), v(WRONG_JSON_TYPE, "/method"));
    assertAssessment(
        with(assessment(), "/configuration", "{}"),
        v(MISSING_MEMBER, "/configuration"),
        v(MISSING_MEMBER, "/configuration"));
    assertAssessment(with(assessment(), "/name", "\"x\""), v(UNKNOWN_MEMBER, "/name"));
  }

  @ParameterizedTest(name = "§6.2 AC-10: mode {0} is INVALID_ENUM_VALUE")
  @ValueSource(strings = {"automatic", "earl:Automatic", "earl:semiauto"})
  void invalidMode(String mode) {
    assertAssessment(
        with(assessment(), "/mode", "\"" + mode + "\""), v(INVALID_ENUM_VALUE, "/mode"));
  }

  @ParameterizedTest(name = "§6.2 AC-24: mode {0} with empty tools is TOOL_REQUIRED")
  @ValueSource(strings = {"earl:automatic", "earl:semiAuto"})
  void toolRequired(String mode) {
    assertAssessment(
        with(with(assessment(), "/mode", "\"" + mode + "\""), "/tools", "[]"),
        v(TOOL_REQUIRED, "/tools"));
  }

  @ParameterizedTest(name = "§6.2 AC-24 EC-14: mode {0} with empty tools is valid")
  @ValueSource(strings = {"earl:manual", "earl:undisclosed", "earl:unknownMode"})
  void toolsOptional(String mode) {
    assertAssessment(with(with(assessment(), "/mode", "\"" + mode + "\""), "/tools", "[]"));
  }

  @Test
  @DisplayName("§6.2 AC-25: a tool has exactly id and a non-empty version")
  void tools() {
    assertAssessment(
        with(assessment(), "/tools/0/version", "\"\""), v(INVALID_VALUE, "/tools/0/version"));
    assertAssessment(
        with(assessment(), "/tools/0/version", "4"), v(WRONG_JSON_TYPE, "/tools/0/version"));
    assertAssessment(
        with(assessment(), "/tools/0/id", "\"geovalidate\""), v(INVALID_URI, "/tools/0/id"));
    assertAssessment(
        with(assessment(), "/tools/0/name", "\"g\""), v(UNKNOWN_MEMBER, "/tools/0/name"));
    assertAssessment(with(assessment(), "/tools/0", "\"g\""), v(WRONG_JSON_TYPE, "/tools/0"));
    assertAssessment(without(assessment(), "/tools/0/version"), v(MISSING_MEMBER, "/tools/0"));
    assertThat(codes(Tool.of("https://t.example", "")))
        .containsExactly(v(INVALID_VALUE, "/version"));
    assertThat(Tool.of("https://t.example", "1").value().toJson())
        .isEqualTo(Fixtures.json("{\"id\": \"https://t.example\", \"version\": \"1\"}"));
  }

  @Test
  @DisplayName("§6.2 AC-3: the assessment builder runs the reading checks")
  void builder() {
    Assessment a = Assessment.read(assessment()).value();
    Assessment.Builder b =
        Assessment.builder()
            .id(a.id())
            .operator(a.operator())
            .mode(a.mode())
            .method(a.method())
            .endedAt(a.endedAt())
            .tools(a.tools());
    assertThat(b.build().value()).isEqualTo(a);
    assertThat(codes(b.tools(List.of()).build())).containsExactly(v(TOOL_REQUIRED, "/tools"));
    assertThat(codes(b.mode(AssessmentMode.MANUAL).startedAt(Instant.ofEpochMilli(1)).build()))
        .containsExactly(v(INVALID_TIMESTAMP, "/startedAt"));
  }
}
