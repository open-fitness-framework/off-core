package org.openfitnessframework.off.core.json;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;

class JsonNumbersTest {

  private static JsonValue json(String text) {
    return OffJson.parse(text.getBytes(UTF_8)).value();
  }

  private static Validation<JsonValue> check(String text) {
    return JsonNumbers.checkIntegerOnly(json(text), "/parameters");
  }

  @ParameterizedTest(name = "§4.1 AC-14: plain integer {0} is accepted")
  @ValueSource(strings = {"5", "-12", "0", "9007199254740991", "-9007199254740991"})
  void plainIntegers(String number) {
    assertThat(check("{\"x\": " + number + "}").isValid()).isTrue();
  }

  @ParameterizedTest(name = "§4.1 AC-14: {0} is rejected with NOT_AN_INTEGER")
  @ValueSource(strings = {"5.0", "5e0", "0.5e1", "-0", "1E2", "-0.0", "1.5"})
  void notAnInteger(String number) {
    Validation<JsonValue> result = check("{\"x\": " + number + "}");
    assertThat(result.violations())
        .extracting(Violation::code, Violation::pointer)
        .containsExactly(tuple(ViolationCode.NOT_AN_INTEGER, "/parameters/x"));
  }

  @ParameterizedTest(name = "§4.1 AC-15: {0} is rejected with INTEGER_OUT_OF_RANGE")
  @ValueSource(strings = {"9007199254740992", "-9007199254740992", "100000000000000000000"})
  void outOfRange(String number) {
    assertThat(check("[" + number + "]").violations())
        .extracting(Violation::code, Violation::pointer)
        .containsExactly(tuple(ViolationCode.INTEGER_OUT_OF_RANGE, "/parameters/0"));
  }

  @Test
  @DisplayName("§4.1 AC-14: every offending number is reported with its pointer, in order")
  void allReported() {
    Validation<JsonValue> result =
        check("{\"a\": 1.0, \"b\": [1, 2e0, {\"c/d\": -0}], \"e\": 9007199254740992}");
    assertThat(result.violations())
        .extracting(Violation::code, Violation::pointer)
        .containsExactly(
            tuple(ViolationCode.NOT_AN_INTEGER, "/parameters/a"),
            tuple(ViolationCode.NOT_AN_INTEGER, "/parameters/b/1"),
            tuple(ViolationCode.NOT_AN_INTEGER, "/parameters/b/2/c~1d"),
            tuple(ViolationCode.INTEGER_OUT_OF_RANGE, "/parameters/e"));
  }

  @Test
  @DisplayName("§4.1 EC-6: empty objects, strings, booleans, null and nested arrays are accepted")
  void nonNumbers() {
    JsonValue value = json("{\"s\": \"5.0\", \"b\": true, \"n\": null, \"a\": [[[]]], \"o\": {}}");
    assertThat(JsonNumbers.checkIntegerOnly(value, "/details").value()).isSameAs(value);
    assertThat(check("{}").isValid()).isTrue();
    assertThat(JsonNumbers.checkIntegerOnly(json("1.5"), "").violations().get(0).pointer())
        .isEmpty();
  }

  @Test
  @DisplayName("§4.1 AC-14: deeply nested subtrees are checked without stack overflow")
  void deepSubtree() {
    JsonLimits limits = JsonLimits.DEFAULTS.withMaxDepth(100_000);
    JsonValue deep =
        OffJson.parse(("[".repeat(50_000) + "1.0" + "]".repeat(50_000)).getBytes(UTF_8), limits)
            .value();
    Validation<JsonValue> result = JsonNumbers.checkIntegerOnly(deep, "");
    assertThat(result.violations()).hasSize(1);
    assertThat(result.violations().get(0).pointer().equals("/0".repeat(50_000))).isTrue();
  }
}
