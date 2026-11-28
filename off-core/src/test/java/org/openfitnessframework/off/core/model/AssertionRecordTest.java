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

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.value.TypedValue;
import org.openfitnessframework.off.core.value.ValueType;

class AssertionRecordTest {

  private static final String TEST = "/assertions/0";
  private static final String MEASUREMENT = "/assertions/1";

  private static JsonValue test() {
    return Fixtures.get(a2Body(), TEST);
  }

  private static JsonValue measurement() {
    return Fixtures.get(a2Body(), MEASUREMENT);
  }

  private static void assertRecord(JsonValue record, String... expected) {
    assertThat(codes(AssertionRecord.read(record))).containsExactly(expected);
  }

  @Test
  @DisplayName("§6.3 AC-27: the A.2 records are valid on their own and round-trip")
  void valid() {
    for (JsonValue r : List.of(test(), measurement())) {
      Validation<AssertionRecord> result = AssertionRecord.read(r);
      assertThat(result.violations()).isEmpty();
      assertThat(result.value().toJson()).isEqualTo(r);
    }
    AssertionRecord m = AssertionRecord.read(measurement()).value();
    assertThat(m.kind()).isEqualTo(RecordKind.MEASUREMENT);
    assertThat(m.executionStatus()).isEqualTo(ExecutionStatus.COMPLETED);
    assertThat(m.result()).isNull();
  }

  @Test
  @DisplayName("§6.3 AC-7: required record members")
  void missing() {
    for (String name :
        List.of("id", "kind", "definition", "parameters", "evidence", "limitations")) {
      assertRecord(without(test(), "/" + name), v(MISSING_MEMBER, ""));
    }
  }

  @Test
  @DisplayName("§6.3 AC-27: record member formats")
  void members() {
    assertRecord(with(test(), "/id", "\"1st\""), v(INVALID_LOCAL_ID, "/id"));
    assertRecord(with(test(), "/id", "1"), v(WRONG_JSON_TYPE, "/id"));
    assertRecord(with(test(), "/parameters", "[]"), v(WRONG_JSON_TYPE, "/parameters"));
    assertRecord(with(test(), "/parameters", "{}"));
    assertRecord(with(test(), "/limitations", "[\"a\", 1]"), v(WRONG_JSON_TYPE, "/limitations/1"));
    assertRecord(with(test(), "/evidence", "\"log\""), v(WRONG_JSON_TYPE, "/evidence"));
    assertRecord(with(test(), "/evidence/0", "null"), v(WRONG_JSON_TYPE, "/evidence/0"));
    assertRecord(with(test(), "/assertedBy", "\"https://assessor.example/a\""));
    assertRecord(with(test(), "/assertedBy", "\"assessor\""), v(INVALID_URI, "/assertedBy"));
    assertRecord(with(test(), "/details", "\"x\""), v(WRONG_JSON_TYPE, "/details"));
    assertRecord(
        with(test(), "/definition/digest/algorithm", "\"sha-512\""),
        v(INVALID_DIGEST, "/definition/digest/algorithm"));
    assertRecord(with(test(), "/note", "\"x\""), v(UNKNOWN_MEMBER, "/note"));
  }

  @ParameterizedTest(name = "§6.3 AC-10: record kind {0} is INVALID_ENUM_VALUE")
  @ValueSource(strings = {"Test", "assertion", ""})
  void kind(String kind) {
    assertRecord(with(test(), "/kind", "\"" + kind + "\""), v(INVALID_ENUM_VALUE, "/kind"));
  }

  @Test
  @DisplayName("§4.1 AC-11: parameters and details accept any JSON except non-integer numbers")
  void freeObjects() {
    assertRecord(
        with(
            test(), "/parameters", "{\"a\": [1, -2, {\"b\": null}], \"c\": true, \"Any\": \"x\"}"));
    assertRecord(
        with(test(), "/parameters", "{\"a\": 1.5, \"b\": [5e0], \"c\": 9007199254740992}"),
        v(NOT_AN_INTEGER, "/parameters/a"),
        v(NOT_AN_INTEGER, "/parameters/b/0"),
        v(INTEGER_OUT_OF_RANGE, "/parameters/c"));
    assertRecord(with(measurement(), "/details", "{\"x\": -0}"), v(NOT_AN_INTEGER, "/details/x"));
    JsonValue r =
        with(test(), "/parameters", "{\"n\": 9007199254740991, \"m\": -9007199254740991}");
    assertThat(AssertionRecord.read(r).value().toJson()).isEqualTo(r);
  }

  @Test
  @DisplayName("§6.3 AC-28: test record form")
  void testForm() {
    assertRecord(without(test(), "/result"), v(RECORD_FORM_MISMATCH, ""));
    assertRecord(
        with(test(), "/executionStatus", "\"completed\""),
        v(RECORD_FORM_MISMATCH, "/executionStatus"));
    assertRecord(
        with(test(), "/value", Fixtures.get(measurement(), "/value")),
        v(RECORD_FORM_MISMATCH, "/value"));
  }

  @ParameterizedTest(name = "§6.3 AC-10 AC-28: outcome {0} is valid")
  @ValueSource(
      strings = {
        "earl:passed",
        "earl:failed",
        "earl:cantTell",
        "earl:inapplicable",
        "earl:untested"
      })
  void outcomes(String outcome) {
    assertRecord(with(test(), "/result/outcome", "\"" + outcome + "\""));
  }

  @Test
  @DisplayName("§6.3 AC-10: result outcome must be exact")
  void outcomeInvalid() {
    assertRecord(
        with(test(), "/result/outcome", "\"earl:Passed\""),
        v(INVALID_ENUM_VALUE, "/result/outcome"));
    assertRecord(with(test(), "/result", "{}"), v(MISSING_MEMBER, "/result"));
    assertRecord(with(test(), "/result/extra", "1"), v(UNKNOWN_MEMBER, "/result/extra"));
  }

  @Test
  @DisplayName("§6.3 AC-29 EC-8: result.reason only with earl:cantTell and only the two values")
  void reason() {
    assertRecord(
        with(
            test(),
            "/result",
            "{\"outcome\": \"earl:cantTell\", \"reason\": \"EXECUTION_ERROR\"}"));
    assertRecord(
        with(test(), "/result", "{\"outcome\": \"earl:cantTell\", \"reason\": \"INCONCLUSIVE\"}"));
    assertRecord(
        with(test(), "/result", "{\"outcome\": \"earl:failed\", \"reason\": \"EXECUTION_ERROR\"}"),
        v(INVALID_VALUE, "/result/reason"));
    assertRecord(
        with(test(), "/result", "{\"outcome\": \"earl:cantTell\", \"reason\": \"TIMEOUT\"}"),
        v(INVALID_VALUE, "/result/reason"));
    assertRecord(
        with(test(), "/result", "{\"outcome\": \"earl:cantTell\", \"reason\": null}"),
        v(WRONG_JSON_TYPE, "/result/reason"));
  }

  @Test
  @DisplayName("§6.3 AC-30: measurement record form")
  void measurementForm() {
    assertRecord(without(measurement(), "/executionStatus"), v(RECORD_FORM_MISMATCH, ""));
    assertRecord(without(measurement(), "/value"), v(RECORD_FORM_MISMATCH, ""));
    assertRecord(
        with(measurement(), "/result", "{\"outcome\": \"earl:passed\"}"),
        v(RECORD_FORM_MISMATCH, "/result"));
    for (String status : List.of("error", "inconclusive", "notExecuted", "inapplicable")) {
      JsonValue r = with(measurement(), "/executionStatus", "\"" + status + "\"");
      assertRecord(without(r, "/value"));
      // EC-9
      assertRecord(r, v(RECORD_FORM_MISMATCH, "/value"));
    }
    assertRecord(
        with(measurement(), "/executionStatus", "\"failed\""),
        v(INVALID_ENUM_VALUE, "/executionStatus"));
  }

  @Test
  @DisplayName("§4.2 / §6.3 EC-7: an invalid typed value gives the typed value code only")
  void invalidValue() {
    assertRecord(
        with(measurement(), "/value/value", "\"1e3\""), v(INVALID_DECIMAL, "/value/value"));
    assertRecord(
        with(measurement(), "/value", "{\"type\": \"decimal\", \"value\": \"1\"}"),
        v(INVALID_TYPED_VALUE, "/value"));
    assertRecord(with(measurement(), "/value", "null"), v(WRONG_JSON_TYPE, "/value"));
    assertRecord(with(measurement(), "/value", "\"0.987\""), v(WRONG_JSON_TYPE, "/value"));
    JsonValue bool = with(measurement(), "/value", "{\"type\": \"boolean\", \"value\": false}");
    assertThat(AssertionRecord.read(bool).value().toJson()).isEqualTo(bool);
  }

  @Test
  @DisplayName("§6.3: with an invalid kind, present members are still validated")
  void invalidKindStillValidates() {
    assertRecord(
        with(with(test(), "/kind", "\"x\""), "/result/outcome", "\"bad\""),
        v(INVALID_ENUM_VALUE, "/kind"),
        v(INVALID_ENUM_VALUE, "/result/outcome"));
  }

  @Test
  @DisplayName("§6.3 AC-32: inside a body, a duplicate evidence ID in one record")
  void evidenceInBody() {
    assertBody(
        with(a2Body(), MEASUREMENT + "/evidence", "[\"log\", \"log\"]"),
        v(DUPLICATE_LOCAL_ID, MEASUREMENT + "/evidence/1"));
  }

  @Test
  @DisplayName("§6.3 AC-3: the builder gives the same violations as reading the equivalent JSON")
  void builder() {
    AssertionRecord m = AssertionRecord.read(measurement()).value();
    AssertionRecord.Builder b =
        AssertionRecord.builder()
            .id(m.id())
            .kind(m.kind())
            .definition(m.definition())
            .parameters(m.parameters())
            .executionStatus(m.executionStatus())
            .value(m.value())
            .details(m.details())
            .evidence(m.evidence())
            .limitations(m.limitations());
    assertThat(b.build().value()).isEqualTo(m);
    b.executionStatus(ExecutionStatus.ERROR).result(TestResult.of(Outcome.PASSED, null).value());
    JsonValue equivalent =
        with(
            with(measurement(), "/executionStatus", "\"error\""),
            "/result",
            "{\"outcome\": \"earl:passed\"}");
    assertThat(codes(b.build()))
        .containsExactly(v(RECORD_FORM_MISMATCH, "/result"), v(RECORD_FORM_MISMATCH, "/value"))
        // the equivalent JSON has result as last member, so only the order differs
        .containsExactlyInAnyOrderElementsOf(codes(AssertionRecord.read(equivalent)));
    assertThat(codes(AssertionRecord.builder().kind(RecordKind.TEST).build()))
        .containsExactly(
            v(MISSING_MEMBER, ""),
            v(MISSING_MEMBER, ""),
            v(MISSING_MEMBER, ""),
            v(MISSING_MEMBER, ""),
            v(MISSING_MEMBER, ""),
            v(RECORD_FORM_MISMATCH, ""));
  }

  @Test
  @DisplayName("§6.3 AC-3: the constructor refuses an invalid record form")
  void constructor() {
    AssertionRecord t = AssertionRecord.read(test()).value();
    TypedValue value = new TypedValue(ValueType.STRING, "x", null);
    assertThatThrownBy(() ->
            new AssertionRecord(
                t.id(),
                t.kind(),
                t.definition(),
                t.parameters(),
                null,
                t.result(),
                null,
                value,
                null,
                t.evidence(),
                t.limitations()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("RECORD_FORM_MISMATCH");
    assertThatThrownBy(() ->
            new AssertionRecord(
                t.id(),
                t.kind(),
                t.definition(),
                (JsonObject) Fixtures.json("{\"a\": 1.0}"),
                null,
                t.result(),
                null,
                null,
                null,
                t.evidence(),
                t.limitations()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("NOT_AN_INTEGER");
  }
}
