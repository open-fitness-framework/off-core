package org.openfitnessframework.off.core.produce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.UNITLESS;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.body;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.codesAndPointers;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.json;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.requirement;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.valid;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.Condition;
import org.openfitnessframework.off.core.model.ExecutionStatus;
import org.openfitnessframework.off.core.model.Outcome;
import org.openfitnessframework.off.core.model.RecordKind;
import org.openfitnessframework.off.core.model.Requirement;
import org.openfitnessframework.off.core.model.ResultReason;
import org.openfitnessframework.off.core.model.TestResult;
import org.openfitnessframework.off.core.value.ComparisonOperator;
import org.openfitnessframework.off.core.value.TypedValue;
import org.openfitnessframework.off.core.value.ValueType;

/** Records started from requirements (AC-1 – AC-4, EC-1). */
class RecordsTest {

  static final TypedValue COMPLETE = new TypedValue(ValueType.DECIMAL, "0.987", UNITLESS);
  static final JsonObject DETAILS =
      (JsonObject) json("{\"eligibleRecords\": \"1000\", \"presentRecords\": \"987\"}");

  static Requirement schema() {
    return requirement(0);
  }

  static Requirement heightCompleteness() {
    return requirement(1);
  }

  /** A requirement with expected boolean on the completeness definition (EC-1). */
  static Requirement booleanOnMeasurement() {
    Requirement r = heightCompleteness();
    return valid(
        Requirement.builder()
            .id("boolean-measurement")
            .description("A boolean measurement.")
            .statement(r.statement())
            .condition(
                new Condition(
                    ComparisonOperator.EQ, new TypedValue(ValueType.BOOLEAN, "true", null)))
            .build());
  }

  @Test
  @DisplayName("§5.2 / §6.3 AC-1: definition and parameters are exactly the statement (JCS-equal)")
  void statementCopied() {
    RecordDraft draft = Records.start(heightCompleteness(), "h");
    AssertionRecord record = valid(draft.completed(COMPLETE, DETAILS).build());
    assertThat(record.definition()).isEqualTo(heightCompleteness().statement().definition());
    assertThat(
            Jcs.parametersEqual(record.parameters(), heightCompleteness().statement().parameters()))
        .isTrue();
    assertThat(draft.id()).isEqualTo("h");
    assertThat(draft.definition()).isEqualTo(record.definition());
    assertThat(draft.parameters()).isEqualTo(record.parameters());
  }

  @Test
  @DisplayName("§6.3 AC-1: kind test for an expected boolean, measurement otherwise")
  void kindFromCondition() {
    assertThat(Records.start(schema(), "s").kind()).isEqualTo(RecordKind.TEST);
    assertThat(Records.start(heightCompleteness(), "h").kind()).isEqualTo(RecordKind.MEASUREMENT);
    assertThat(Records.kindOf(schema())).isEqualTo(RecordKind.TEST);
    assertThat(Records.kindOf(heightCompleteness())).isEqualTo(RecordKind.MEASUREMENT);
  }

  @Test
  @DisplayName("§6.3 AC-1 / EC-1: boolean on a measurement definition starts a test, overridable")
  void kindOverride() {
    assertThat(Records.start(booleanOnMeasurement(), "b").kind()).isEqualTo(RecordKind.TEST);
    RecordDraft measurement = Records.start(booleanOnMeasurement(), "b", RecordKind.MEASUREMENT);
    assertThat(measurement.kind()).isEqualTo(RecordKind.MEASUREMENT);
    AssertionRecord record =
        valid(measurement.completed(new TypedValue(ValueType.BOOLEAN, "true", null)).build());
    assertThat(record.kind()).isEqualTo(RecordKind.MEASUREMENT);
    assertThat(record.executionStatus()).isEqualTo(ExecutionStatus.COMPLETED);
  }

  @Test
  @DisplayName("§6.3 AC-2: every test short form gives the valid form without status or value")
  void testShortForms() {
    RecordDraft d = Records.start(schema(), "conformity");
    assertTest(d.passed(), Outcome.PASSED, null);
    assertTest(d.failed(), Outcome.FAILED, null);
    assertTest(
        d.cantTell(ResultReason.EXECUTION_ERROR), Outcome.CANT_TELL, ResultReason.EXECUTION_ERROR);
    assertTest(d.cantTell(ResultReason.INCONCLUSIVE), Outcome.CANT_TELL, ResultReason.INCONCLUSIVE);
    assertTest(d.cantTell(), Outcome.CANT_TELL, null);
    assertTest(d.inapplicable(), Outcome.INAPPLICABLE, null);
    assertTest(d.untested(), Outcome.UNTESTED, null);
  }

  private static void assertTest(
      RecordDraft draft, Outcome outcome, @Nullable ResultReason reason) {
    AssertionRecord record = valid(draft.build());
    assertThat(record.kind()).isEqualTo(RecordKind.TEST);
    assertThat(record.result()).isEqualTo(new TestResult(outcome, reason));
    assertThat(record.executionStatus()).isNull();
    assertThat(record.value()).isNull();
  }

  @Test
  @DisplayName("§6.3 AC-3: every measurement short form gives the valid form")
  void measurementShortForms() {
    RecordDraft d = Records.start(heightCompleteness(), "heightCompleteness");
    AssertionRecord completed = valid(d.completed(COMPLETE).build());
    assertThat(completed.executionStatus()).isEqualTo(ExecutionStatus.COMPLETED);
    assertThat(completed.value()).isEqualTo(COMPLETE);
    assertThat(completed.details()).isNull();
    assertThat(completed.result()).isNull();
    AssertionRecord detailed = valid(d.completed(COMPLETE, DETAILS).build());
    assertThat(detailed.details()).isEqualTo(DETAILS);
    assertMeasurement(d.error(), ExecutionStatus.ERROR);
    assertMeasurement(d.inconclusive(), ExecutionStatus.INCONCLUSIVE);
    assertMeasurement(d.notExecuted(), ExecutionStatus.NOT_EXECUTED);
    assertMeasurement(d.inapplicable(), ExecutionStatus.INAPPLICABLE);
  }

  private static void assertMeasurement(RecordDraft draft, ExecutionStatus status) {
    AssertionRecord record = valid(draft.build());
    assertThat(record.kind()).isEqualTo(RecordKind.MEASUREMENT);
    assertThat(record.executionStatus()).isEqualTo(status);
    assertThat(record.value()).isNull();
    assertThat(record.result()).isNull();
  }

  @Test
  @DisplayName("§6.3 AC-2 / AC-3: a later short form replaces the earlier one")
  void shortFormsReplace() {
    AssertionRecord record =
        valid(Records.start(heightCompleteness(), "h").completed(COMPLETE).error().build());
    assertThat(record.executionStatus()).isEqualTo(ExecutionStatus.ERROR);
    assertThat(record.value()).isNull();
    AssertionRecord test = valid(Records.start(schema(), "s").failed().passed().build());
    assertThat(test.result()).isEqualTo(new TestResult(Outcome.PASSED, null));
  }

  @Test
  @DisplayName("§10.3 AC-4: a record from the helpers matches its requirement exactly")
  void matchesRequirement() {
    for (Requirement r : List.of(schema(), heightCompleteness())) {
      RecordDraft d = Records.start(r, "r");
      AssertionRecord record =
          valid(
              (d.kind() == RecordKind.TEST ? d.passed() : d.completed(COMPLETE, DETAILS)).build());
      assertThat(record.definition()).isEqualTo(r.statement().definition());
      assertThat(Jcs.parametersEqual(record.parameters(), r.statement().parameters())).isTrue();
    }
  }

  @Test
  @DisplayName("§6.3 AC-4: evidence, limitations, assertedBy and details can be set")
  void optionalMembers() {
    AssertionRecord record =
        valid(
            Records.start(schema(), "conformity")
                .passed()
                .evidence(List.of("log"))
                .limitations(List.of("Sampled."))
                .assertedBy("https://validator.example/issuer")
                .details((JsonObject) json("{\"checked\": \"12\"}"))
                .build());
    assertThat(record.evidence()).containsExactly("log");
    assertThat(record.limitations()).containsExactly("Sampled.");
    assertThat(record.assertedBy()).isEqualTo("https://validator.example/issuer");
    assertThat(record.details()).isEqualTo(json("{\"checked\": \"12\"}"));
    AssertionRecord cleared =
        valid(
            Records.start(heightCompleteness(), "h")
                .details(DETAILS)
                .details(null)
                .error()
                .assertedBy(null)
                .build());
    assertThat(cleared.details()).isNull();
    assertThat(cleared.assertedBy()).isNull();
  }

  @Test
  @DisplayName("§6.3 AC-4: the A.2 records are reproduced by the helpers")
  void appendixRecords() {
    AssertionRecord conformity =
        valid(Records.start(schema(), "conformity").passed().evidence(List.of("log")).build());
    AssertionRecord height =
        valid(
            Records.start(heightCompleteness(), "heightCompleteness")
                .completed(COMPLETE, DETAILS)
                .evidence(List.of("log"))
                .build());
    assertThat(List.of(conformity, height)).isEqualTo(body().assertions());
  }

  @Test
  @DisplayName("§6.3 AC-4: build() runs the PROJ-4 checks")
  void buildChecks() {
    assertThat(
            codesAndPointers(
                Records.start(schema(), "not a local id!").passed().build().violations()))
        .containsExactly("INVALID_LOCAL_ID /id");
    assertThat(codesAndPointers(Records.start(schema(), "s").build().violations()))
        .containsExactly("RECORD_FORM_MISMATCH ");
    assertThat(Records.start(schema(), "s").completed(COMPLETE).build().violations())
        .extracting(v -> v.code().name())
        .contains("RECORD_FORM_MISMATCH");
    assertThat(Records.start(heightCompleteness(), "h").passed().build().violations())
        .extracting(v -> v.code().name())
        .contains("RECORD_FORM_MISMATCH");
    assertThat(
            codesAndPointers(
                Records.start(schema(), "s").passed().assertedBy("not a uri").build().violations()))
        .containsExactly("INVALID_URI /assertedBy");
  }

  @Test
  @DisplayName("AC-18: a draft is immutable; every change returns a new draft")
  void immutable() {
    RecordDraft start = Records.start(schema(), "s");
    RecordDraft passed = start.passed().evidence(List.of("log"));
    assertThat(passed).isNotSameAs(start);
    assertThat(start.build().isValid()).isFalse();
    assertThat(valid(passed.build()).evidence()).containsExactly("log");
  }

  @Test
  @SuppressWarnings("NullAway")
  @DisplayName("Programming errors: null arguments are rejected")
  void nulls() {
    assertThatNullPointerException().isThrownBy(() -> Records.start(null, "s"));
    assertThatNullPointerException().isThrownBy(() -> Records.start(schema(), null));
    assertThatNullPointerException()
        .isThrownBy(() -> Records.start(schema(), "s", (RecordKind) null));
    assertThatNullPointerException().isThrownBy(() -> Records.start(schema(), "s").cantTell(null));
    assertThatNullPointerException()
        .isThrownBy(() -> Records.start(heightCompleteness(), "h").completed(null));
    assertThatNullPointerException()
        .isThrownBy(() -> Records.start(heightCompleteness(), "h").completed(COMPLETE, null));
  }
}
