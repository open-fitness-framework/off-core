package org.openfitnessframework.off.core.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.definition.DefinitionFixtures.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.json.JsonObject;

class HeightCompletenessPluginTest {

  private static final SupportedDefinitions SET =
      set(plugged(completeness(), new HeightCompletenessPlugin(ref(completeness()))));

  private static RecordCheck check(String value, String present, String eligible) {
    JsonObject record =
        (JsonObject)
            with(
                with(
                    with(completenessRecord(), "/value/value", "\"" + value + "\""),
                    "/details/presentRecords",
                    present),
                "/details/eligibleRecords",
                eligible);
    return SET.checkRecord(record(record), context());
  }

  @Test
  @DisplayName("§7.3 AC-27: value = presentRecords / eligibleRecords truncated to 12 places")
  void consistent() {
    assertThat(check("0.987", "\"987\"", "\"1000\"")).isInstanceOf(RecordCheck.Consistent.class);
    assertThat(check("0.666666666666", "\"2\"", "\"3\""))
        .isInstanceOf(RecordCheck.Consistent.class);
    assertThat(check("0.98700", "\"987\"", "\"1000\"")).isInstanceOf(RecordCheck.Consistent.class);
    assertThat(check("1", "\"5\"", "\"5\"")).isInstanceOf(RecordCheck.Consistent.class);
  }

  @Test
  @DisplayName("§7.3 AC-27: a different value → INVALID_VALUE at /value")
  void differentValue() {
    assertThat(codes(check("0.666666666667", "\"2\"", "\"3\"")))
        .containsExactly("INVALID_VALUE /value");
    assertThat(codes(check("0.986", "\"987\"", "\"1000\"")))
        .containsExactly("INVALID_VALUE /value");
  }

  @Test
  @DisplayName("§7.3 AC-27: counts that are not integer strings → INVALID_VALUE at /details/…")
  void notIntegerStrings() {
    assertThat(codes(check("0.987", "987", "\"1000\"")))
        .containsExactly("INVALID_VALUE /details/presentRecords");
    assertThat(codes(check("0.987", "\"987\"", "\"1e3\"")))
        .containsExactly("INVALID_VALUE /details/eligibleRecords");
    assertThat(codes(check("0.987", "\"-1\"", "\"01000\"")))
        .containsExactly(
            "INVALID_VALUE /details/eligibleRecords", "INVALID_VALUE /details/presentRecords");
  }

  @Test
  @DisplayName("§7.3 AC-27: eligibleRecords \"0\" with a completed measurement → INCONCLUSIVE")
  void noEligibleRecords() {
    assertThat(codes(check("0", "\"0\"", "\"0\""))).containsExactly("INCONCLUSIVE /value");
  }
}
