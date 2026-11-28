package org.openfitnessframework.off.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ValidationTest {

  private static final Violation SYNTAX =
      new Violation(ViolationCode.JSON_SYNTAX, "", "bad", new SourcePosition(0, 1, 1));

  @Test
  @DisplayName("§4.1 AC-1: a valid result holds the value and no violations")
  void valid() {
    Validation<String> result = Validation.valid("x");
    assertThat(result.isValid()).isTrue();
    assertThat(result.value()).isEqualTo("x");
    assertThat(result.violations()).isEmpty();
    assertThat(result.map(String::length).value()).isEqualTo(1);
  }

  @Test
  @DisplayName("§4.1 AC-1: an invalid result holds a non-empty list of violations")
  void invalid() {
    List<Violation> list = new ArrayList<>(List.of(SYNTAX));
    Validation<String> result = Validation.invalid(list);
    list.clear();
    assertThat(result.isValid()).isFalse();
    assertThat(result.violations()).containsExactly(SYNTAX);
    assertThat(result.map(String::length).violations()).containsExactly(SYNTAX);
    assertThat(Validation.<String>invalid(SYNTAX)).isEqualTo(result);
    assertThatThrownBy(result::value).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> Validation.invalid(List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("§4.1 AC-1: a violation has code, JSON Pointer, message and optional position")
  void violation() {
    Violation v = new Violation(ViolationCode.INVALID_URI, "/a~1b/0", "msg");
    assertThat(v.code()).isEqualTo(ViolationCode.INVALID_URI);
    assertThat(v.pointer()).isEqualTo("/a~1b/0");
    assertThat(v.message()).isEqualTo("msg");
    assertThat(v.sourcePosition()).isEmpty();
    assertThat(SYNTAX.sourcePosition()).contains(new SourcePosition(0, 1, 1));
    assertThatThrownBy(() -> new Violation(ViolationCode.INVALID_URI, "a", "msg"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("§4.1 AC-2: violations at the same place are ordered by code")
  void orderByCode() {
    List<Violation> list =
        new ArrayList<>(
            List.of(
                new Violation(ViolationCode.UNIT_MISMATCH, "", "u"),
                new Violation(ViolationCode.OPERATOR_NOT_ALLOWED, "", "o"),
                new Violation(ViolationCode.TYPE_MISMATCH, "", "t")));
    list.sort(Violation.BY_CODE);
    assertThat(list)
        .extracting(Violation::code)
        .containsExactly(
            ViolationCode.OPERATOR_NOT_ALLOWED,
            ViolationCode.TYPE_MISMATCH,
            ViolationCode.UNIT_MISMATCH);
  }

  @Test
  @DisplayName("§4.1: a source position has offset from 0, line and column from 1")
  void sourcePosition() {
    assertThat(new SourcePosition(5, 2, 3)).hasToString("byte 5 (line 2, column 3)");
    assertThatThrownBy(() -> new SourcePosition(-1, 1, 1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new SourcePosition(0, 0, 1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new SourcePosition(0, 1, 0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("§4.1/§4.2 AC-3: every code has its documented spec reason code mapping")
  void reasonCodeMapping() {
    Map<ViolationCode, Optional<String>> expected =
        Map.ofEntries(
            Map.entry(ViolationCode.RESOURCE_LIMIT, Optional.of("RESOURCE_LIMIT")),
            Map.entry(ViolationCode.NOT_AN_INTEGER, Optional.of("INVALID_VALUE")),
            Map.entry(ViolationCode.INTEGER_OUT_OF_RANGE, Optional.of("INVALID_VALUE")),
            Map.entry(ViolationCode.INVALID_DECIMAL, Optional.of("INVALID_VALUE")),
            Map.entry(ViolationCode.INVALID_INTEGER_STRING, Optional.of("INVALID_VALUE")),
            Map.entry(ViolationCode.INVALID_TYPED_VALUE, Optional.of("INVALID_VALUE")),
            Map.entry(ViolationCode.TYPE_MISMATCH, Optional.of("INVALID_VALUE")),
            Map.entry(ViolationCode.OPERATOR_NOT_ALLOWED, Optional.of("INVALID_VALUE")),
            Map.entry(ViolationCode.UNIT_MISMATCH, Optional.of("UNIT_MISMATCH")),
            Map.entry(ViolationCode.INVALID_TIMESTAMP, Optional.of("INVALID_TIME")),
            Map.entry(ViolationCode.INVALID_DURATION, Optional.of("INVALID_TIME")),
            Map.entry(ViolationCode.JSON_SYNTAX, Optional.empty()),
            Map.entry(ViolationCode.INVALID_ENCODING, Optional.empty()),
            Map.entry(ViolationCode.DUPLICATE_MEMBER, Optional.empty()),
            Map.entry(ViolationCode.INVALID_URI, Optional.empty()),
            Map.entry(ViolationCode.HTTPS_REQUIRED, Optional.empty()),
            Map.entry(ViolationCode.INVALID_LOCAL_ID, Optional.empty()),
            Map.entry(ViolationCode.SPEC_VERSION_MISMATCH, Optional.empty()));
    // the codes of later features are checked in their own tests (PROJ-4: ViolationCodeMappingTest)
    expected.forEach(
        (code, reason) -> assertThat(code.specReasonCode()).as(code.name()).isEqualTo(reason));
  }
}
