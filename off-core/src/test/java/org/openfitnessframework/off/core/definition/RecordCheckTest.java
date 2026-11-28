package org.openfitnessframework.off.core.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.definition.DefinitionFixtures.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionDefinition;
import org.openfitnessframework.off.core.model.AssertionRecord;

class RecordCheckTest {

  /** A plug-in that records its calls and finds nothing. */
  static final class CountingPlugin implements DefinitionPlugin {
    final ArtifactRef ref;
    final List<AssertionRecord> calls = new ArrayList<>();

    CountingPlugin(ArtifactRef ref) {
      this.ref = ref;
    }

    @Override
    public ArtifactRef definition() {
      return ref;
    }

    @Override
    public List<Violation> checkRecord(
        AssertionRecord record, AssertionDefinition definition, ReportContext context) {
      calls.add(record);
      return List.of();
    }
  }

  private static final SupportedDefinitions SET =
      set(generic(completeness()), generic(conformity()), generic(length()));

  private static RecordCheck check(JsonValue record) {
    return SET.checkRecord(record(record), context());
  }

  private static JsonObject lengthRecord(String value) {
    return (JsonObject)
        with(
            with(
                with(completenessRecord(), "/definition", ref(length()).toJson()),
                "/value",
                "{\"type\": \"integer\", \"value\": \"" + value + "\", \"unit\": \"" + KM + "\"}"),
            "/parameters",
            "{}");
  }

  @Test
  @DisplayName("§7.1 AC-8: a record with an unsupported definition is unsupported, no check runs")
  void unsupported() {
    JsonObject record =
        (JsonObject)
            with(
                with(completenessRecord(), "/definition/id", "\"https://defs.example.org/x/2\""),
                "/kind",
                "\"test\"");
    JsonObject test =
        (JsonObject)
            with(
                without(without(without(record, "/executionStatus"), "/value"), "/details"),
                "/result",
                "{\"outcome\": \"earl:passed\"}");
    RecordCheck result = check(test);
    assertThat(result).isInstanceOf(RecordCheck.Unsupported.class);
    assertThat(((RecordCheck.Unsupported) result).definition().id())
        .isEqualTo("https://defs.example.org/x/2");
    assertThat(result.problems()).isEmpty();
  }

  @Test
  @DisplayName("§6.3 AC-16: a record that passes all checks is consistent")
  void consistent() {
    assertThat(check(completenessRecord())).isInstanceOf(RecordCheck.Consistent.class);
    assertThat(check(conformityRecord())).isInstanceOf(RecordCheck.Consistent.class);
    assertThat(check(completenessRecord()).problems()).isEmpty();
  }

  @Test
  @DisplayName("§6.3 AC-9 / EC-4: a test record for a measurement definition → KIND_MISMATCH")
  void kindMismatch() {
    CountingPlugin plugin = new CountingPlugin(ref(completeness()));
    SupportedDefinitions set = set(plugged(completeness(), plugin));
    JsonObject test =
        (JsonObject)
            with(
                with(
                    without(
                        without(without(completenessRecord(), "/executionStatus"), "/value"),
                        "/details"),
                    "/kind",
                    "\"test\""),
                "/result",
                "{\"outcome\": \"earl:passed\"}");
    RecordCheck result = set.checkRecord(record(test), context());
    assertThat(codes(result)).containsExactly("KIND_MISMATCH /kind");
    assertThat(plugin.calls).isEmpty();
  }

  @Test
  @DisplayName("§6.3 AC-9: a measurement record for a test definition → KIND_MISMATCH only")
  void measurementForTest() {
    JsonObject record =
        (JsonObject)
            with(
                with(completenessRecord(), "/definition", ref(conformity()).toJson()),
                "/parameters",
                "{\"schema\": {\"id\": \"a\", \"digest\": {}}}");
    assertThat(codes(check(record))).containsExactly("KIND_MISMATCH /kind");
  }

  @Test
  @DisplayName("§7.1 AC-10: parameters not satisfying parameterSchema → SCHEMA_VIOLATION")
  void schemaViolation() {
    JsonObject record =
        (JsonObject) with(completenessRecord(), "/parameters", "{\"attribute\": \"\"}");
    RecordCheck result = check(record);
    assertThat(codes(result)).containsExactly("SCHEMA_VIOLATION /parameters/attribute");
    assertThat(result.problems().get(0).message()).contains("minLength");
  }

  @Test
  @DisplayName("§7.1 AC-10: missing and additional parameters → SCHEMA_VIOLATION per problem")
  void schemaViolations() {
    JsonObject record = (JsonObject) with(completenessRecord(), "/parameters", "{\"other\": 1}");
    assertThat(codes(check(record)))
        .containsExactly("SCHEMA_VIOLATION /parameters", "SCHEMA_VIOLATION /parameters");
  }

  @Test
  @DisplayName(
      "§7.1 AC-10 / EC-3: parameters are checked for every status; error has no other check")
  void errorStatus() {
    JsonObject record =
        (JsonObject)
            with(
                with(
                    without(without(completenessRecord(), "/value"), "/details"),
                    "/executionStatus",
                    "\"error\""),
                "/parameters",
                "{}");
    assertThat(codes(check(record))).containsExactly("SCHEMA_VIOLATION /parameters");
    JsonObject ok =
        (JsonObject)
            with(
                without(without(completenessRecord(), "/value"), "/details"),
                "/executionStatus",
                "\"error\"");
    assertThat(check(ok)).isInstanceOf(RecordCheck.Consistent.class);
  }

  @Test
  @DisplayName("§7.1 AC-10: test records are checked against parameterSchema too")
  void testRecordSchema() {
    JsonObject record = (JsonObject) with(conformityRecord(), "/parameters", "{\"schema\": 1}");
    assertThat(codes(check(record))).containsExactly("SCHEMA_VIOLATION /parameters/schema");
  }

  @Test
  @DisplayName("§7.1 AC-11: value.type differing from valueType → VALUE_TYPE_MISMATCH")
  void valueTypeMismatch() {
    JsonObject record =
        (JsonObject)
            with(
                completenessRecord(),
                "/value",
                "{\"type\": \"integer\", \"value\": \"1\", \"unit\": \"" + UNITLESS + "\"}");
    assertThat(codes(check(record))).containsExactly("VALUE_TYPE_MISMATCH /value");
  }

  @Test
  @DisplayName("§7.1 AC-11: value.unit differing from unit (exact string) → UNIT_MISMATCH")
  void unitMismatch() {
    JsonObject record =
        (JsonObject)
            with(
                completenessRecord(),
                "/value",
                "{\"type\": \"decimal\", \"value\": \"0.987\", \"unit\": \"" + UNITLESS + "/\"}");
    assertThat(codes(check(record))).containsExactly("UNIT_MISMATCH /value");
  }

  @Test
  @DisplayName("§7.1 AC-12: values below minimum or above maximum → OUT_OF_RANGE; bounds accepted")
  void outOfRange() {
    assertThat(codes(check(value("-0.001")))).containsExactly("OUT_OF_RANGE /value");
    assertThat(codes(check(value("1.0000000001")))).containsExactly("OUT_OF_RANGE /value");
    assertThat(check(value("0"))).isInstanceOf(RecordCheck.Consistent.class);
    assertThat(check(value("1"))).isInstanceOf(RecordCheck.Consistent.class);
    assertThat(check(value("1.000"))).isInstanceOf(RecordCheck.Consistent.class);
  }

  @Test
  @DisplayName("§7.1 EC-5: \"0.980\" with a range maximum \"0.98\" is accepted (exact comparison)")
  void exactComparison() {
    JsonObject definition = (JsonObject) with(completeness(), "/range/maximum/value", "\"0.98\"");
    SupportedDefinitions set = set(generic(definition));
    JsonObject record =
        (JsonObject)
            with(
                with(completenessRecord(), "/definition", ref(definition).toJson()),
                "/value/value",
                "\"0.980\"");
    assertThat(set.checkRecord(record(record), context()))
        .isInstanceOf(RecordCheck.Consistent.class);
    JsonObject above = (JsonObject) with(record, "/value/value", "\"0.9800000000001\"");
    assertThat(codes(set.checkRecord(record(above), context())))
        .containsExactly("OUT_OF_RANGE /value");
  }

  @Test
  @DisplayName("§7.1 EC-2: a range with only a minimum checks only the lower bound")
  void onlyMinimum() {
    assertThat(codes(check(lengthRecord("9")))).containsExactly("OUT_OF_RANGE /value");
    assertThat(check(lengthRecord("10"))).isInstanceOf(RecordCheck.Consistent.class);
    assertThat(check(lengthRecord("99999999999999999999999")))
        .isInstanceOf(RecordCheck.Consistent.class);
  }

  @Test
  @DisplayName("§7.1 AC-13: details lacking a requiredDetails member → MISSING_REQUIRED_DETAIL")
  void missingDetail() {
    JsonObject record = (JsonObject) without(completenessRecord(), "/details/presentRecords");
    RecordCheck result = check(record);
    assertThat(codes(result)).containsExactly("MISSING_REQUIRED_DETAIL /details");
    assertThat(result.problems().get(0).message()).contains("presentRecords");
    JsonObject noDetails = (JsonObject) without(completenessRecord(), "/details");
    assertThat(codes(check(noDetails)))
        .containsExactly("MISSING_REQUIRED_DETAIL ", "MISSING_REQUIRED_DETAIL ");
  }

  @Test
  @DisplayName("§7.1 AC-13: requiredDetails is not checked for measurements without a value")
  void detailsOnlyForCompleted() {
    for (String status : List.of("inconclusive", "notExecuted", "inapplicable", "error")) {
      JsonObject record =
          (JsonObject)
              with(
                  without(without(completenessRecord(), "/value"), "/details"),
                  "/executionStatus",
                  "\"" + status + "\"");
      assertThat(check(record)).as(status).isInstanceOf(RecordCheck.Consistent.class);
    }
  }

  @Test
  @DisplayName("§6.3 AC-14: several generic problems are all reported by pointer, then code")
  void allProblems() {
    CountingPlugin plugin = new CountingPlugin(ref(completeness()));
    SupportedDefinitions set = set(plugged(completeness(), plugin));
    JsonObject record =
        (JsonObject)
            with(
                with(
                    without(completenessRecord(), "/details"), "/parameters", "{\"attribute\": 5}"),
                "/value/value",
                "\"2\"");
    RecordCheck result = set.checkRecord(record(record), context());
    assertThat(result).isInstanceOf(RecordCheck.Excluded.class);
    assertThat(codes(result))
        .containsExactly(
            "MISSING_REQUIRED_DETAIL ",
            "MISSING_REQUIRED_DETAIL ",
            "SCHEMA_VIOLATION /parameters/attribute",
            "OUT_OF_RANGE /value");
    assertThat(plugin.calls).isEmpty();
  }

  @Test
  @DisplayName("§7.1 AC-15: the plug-in runs after the generic checks pass; generic only runs none")
  void pluginAfterGeneric() {
    CountingPlugin plugin = new CountingPlugin(ref(completeness()));
    SupportedDefinitions set = set(plugged(completeness(), plugin));
    assertThat(set.checkRecord(record(completenessRecord()), context()))
        .isInstanceOf(RecordCheck.Consistent.class);
    assertThat(plugin.calls).hasSize(1);
  }

  @Test
  @DisplayName("§6.3 AC-14: Excluded needs at least one problem")
  void excludedNeedsProblem() {
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> new RecordCheck.Excluded(List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private static JsonObject value(String value) {
    return (JsonObject) with(completenessRecord(), "/value/value", "\"" + value + "\"");
  }
}
