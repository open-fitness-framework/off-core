package org.openfitnessframework.off.conformance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.definition.ReportContext;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.AssertionDefinition;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.FitnessReport;

/** The §7.3 example plug-in (AC-18, behaviour of PROJ-7 AC-27). */
class HeightCompletenessPluginTest {

  private static final byte[] DEFINITION =
      Cases.sampleFile("evaluate-appendix-a", "definitions/attribute-completeness-1.0.json");
  private static final byte[] BODY = Cases.sampleFile("sign-appendix-a", "report-body.json");

  private final HeightCompletenessPlugin plugin = new HeightCompletenessPlugin();

  private List<String> check(JsonValue value, JsonValue present, JsonValue eligible) {
    JsonObject body = (JsonObject) OffJson.parse(BODY).value();
    JsonObject record =
        (JsonObject) ((JsonArray) body.get("assertions").orElseThrow()).elements().get(1);
    Map<String, JsonValue> members = new LinkedHashMap<>(record.members());
    Map<String, JsonValue> typed =
        new LinkedHashMap<>(((JsonObject) record.get("value").orElseThrow()).members());
    typed.put("value", value);
    members.put("value", new JsonObject(typed));
    Map<String, JsonValue> details = new LinkedHashMap<>();
    details.put("presentRecords", present);
    details.put("eligibleRecords", eligible);
    members.put("details", new JsonObject(details));
    AssertionRecord parsed = AssertionRecord.read(new JsonObject(members)).value();
    List<String> codes = new ArrayList<>();
    for (Violation v : plugin.checkRecord(parsed, definition(), context())) {
      codes.add(v.code() + " " + v.pointer());
    }
    return codes;
  }

  private List<String> check(String value, String present, String eligible) {
    return check(new JsonString(value), new JsonString(present), new JsonString(eligible));
  }

  private static AssertionDefinition definition() {
    return AssertionDefinition.read(DEFINITION).value();
  }

  private static ReportContext context() {
    return ReportContext.of(FitnessReport.read(BODY).value());
  }

  @Test
  @DisplayName("AC-18: the plug-in is bound to the Appendix A §7.3 definition")
  void reference() {
    assertThat(plugin.definition()).isEqualTo(HeightCompletenessPlugin.REF);
    assertThat(HeightCompletenessPlugin.REF.digest()).isEqualTo(Digests.sha256(DEFINITION));
    assertThat(HeightCompletenessPlugin.REF.id()).isEqualTo(definition().id());
  }

  @Test
  @DisplayName("§7.3 AC-18: value = presentRecords / eligibleRecords truncated to 12 places")
  void consistent() {
    assertThat(check("0.987", "987", "1000")).isEmpty();
    assertThat(check("0.666666666666", "2", "3")).isEmpty();
    assertThat(check("0.98700", "987", "1000")).isEmpty();
    assertThat(check("1", "5", "5")).isEmpty();
  }

  @Test
  @DisplayName("§7.3 AC-18: a different value → INVALID_VALUE at /value")
  void differentValue() {
    assertThat(check("0.666666666667", "2", "3")).containsExactly("INVALID_VALUE /value");
    assertThat(check("0.986", "987", "1000")).containsExactly("INVALID_VALUE /value");
  }

  @Test
  @DisplayName("§7.3 AC-18: counts that are not integer strings → INVALID_VALUE at /details/…")
  void notIntegerStrings() {
    assertThat(check("0.987", "1e3", "1000"))
        .containsExactly("INVALID_VALUE /details/presentRecords");
    assertThat(check("0.987", "987", "01000"))
        .containsExactly("INVALID_VALUE /details/eligibleRecords");
    assertThat(check(new JsonString("0.987"), new JsonArray(List.of()), new JsonString("-1")))
        .containsExactly(
            "INVALID_VALUE /details/presentRecords", "INVALID_VALUE /details/eligibleRecords");
  }

  @Test
  @DisplayName("§7.3 AC-18: eligibleRecords \"0\" with a completed measurement → INCONCLUSIVE")
  void noEligibleRecords() {
    assertThat(check("0", "0", "0")).containsExactly("INCONCLUSIVE /value");
  }

  @Test
  @DisplayName("§7.3 AC-18: a record without value or details is not checked")
  void notCompleted() {
    JsonObject body = (JsonObject) OffJson.parse(BODY).value();
    JsonObject record =
        (JsonObject) ((JsonArray) body.get("assertions").orElseThrow()).elements().get(1);
    Map<String, JsonValue> members = new LinkedHashMap<>(record.members());
    members.remove("value");
    members.remove("details");
    members.put("executionStatus", new JsonString("error"));
    AssertionRecord parsed = AssertionRecord.read(new JsonObject(members)).value();
    assertThat(plugin.checkRecord(parsed, definition(), context())).isEmpty();
  }
}
