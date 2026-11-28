package org.openfitnessframework.off.core.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.definition.DefinitionFixtures.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.model.FitnessProfile;

class DefinitionQualityTest {

  static final Path MAIN = Path.of("src/main/java/org/openfitnessframework/off/core/definition");

  private static JsonObject badRecord() {
    return (JsonObject)
        with(
            with(without(completenessRecord(), "/details"), "/parameters", "{\"x\": 1500}"),
            "/value/value",
            "\"7\"");
  }

  private static String snapshot() {
    SupportedDefinitions set =
        set(
            plugged(completeness(), new HeightCompletenessPlugin(ref(completeness()))),
            generic(conformity()),
            generic(length()));
    FitnessProfile profile =
        profile(
            requirement(
                "a", ref(conformity()), "{}", "eq", "{\"type\": \"string\", \"value\": \"\"}"),
            requirement(
                "b",
                ref(completeness()),
                "{\"attribute\": 1}",
                "eq",
                "{\"type\": \"decimal\", \"value\": \"1\", \"unit\": \"" + M + "\"}"));
    return set.supported()
        + "|"
        + set.checkRecord(record(badRecord()), context())
        + "|"
        + set.checkRequirements(profile).violations();
  }

  @Test
  @DisplayName("§7.1 AC-28: the same set, record and profile give identical results every time")
  void deterministic() {
    String first = snapshot();
    for (int i = 0; i < 3; i++) {
      assertThat(snapshot()).isEqualTo(first);
    }
  }

  @Test
  @DisplayName("§7.1 AC-28: results are independent of locale and time zone")
  void localeAndTimeZone() {
    Locale locale = Locale.getDefault();
    TimeZone zone = TimeZone.getDefault();
    String reference = snapshot();
    try {
      for (String tag : List.of("de-DE", "tr-TR", "ar-SA", "ja-JP-u-ca-japanese")) {
        Locale.setDefault(Locale.forLanguageTag(tag));
        TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"));
        assertThat(snapshot()).as(tag).isEqualTo(reference);
      }
    } finally {
      Locale.setDefault(locale);
      TimeZone.setDefault(zone);
    }
  }

  @Test
  @DisplayName("§7.1 AC-28: each parameterSchema is compiled once when the set is built")
  void compiledOnce() {
    SupportedDefinitions set = set(generic(completeness()));
    SupportedDefinition supported = set.find(ref(completeness())).orElseThrow();
    var schema = supported.schema();
    set.checkRecord(record(badRecord()), context());
    set.checkRecord(record(completenessRecord()), context());
    assertThat(set.find(ref(completeness())).orElseThrow().schema()).isSameAs(schema);
  }

  @Test
  @DisplayName("§7.1 AC-30: the set is safe to use from several threads")
  void threadSafe() {
    SupportedDefinitions set =
        set(plugged(completeness(), new HeightCompletenessPlugin(ref(completeness()))));
    String expected = String.valueOf(set.checkRecord(record(badRecord()), context()));
    List<String> results =
        IntStream.range(0, 200)
            .parallel()
            .mapToObj(i ->
                String.valueOf(
                    set.checkRecord(
                        record(i % 2 == 0 ? badRecord() : completenessRecord()), context())))
            .toList();
    for (int i = 0; i < results.size(); i += 2) {
      assertThat(results.get(i)).isEqualTo(expected);
      assertThat(results.get(i + 1)).isEqualTo("Consistent[]");
    }
  }

  static List<Path> sources() throws IOException {
    try (Stream<Path> files = Files.walk(MAIN)) {
      return files.filter(p -> p.toString().endsWith(".java")).toList();
    }
  }

  @Test
  @DisplayName("§7.1 AC-30: no network, file system, clock or global mutable state in definition")
  void noNetworkFileClockOrGlobalState() throws IOException {
    List<Path> sources = sources();
    assertThat(sources).hasSizeGreaterThan(10);
    for (Path p : sources) {
      String s = Files.readString(p, StandardCharsets.UTF_8);
      assertThat(s)
          .as(p.toString())
          .doesNotContain("java.net.")
          .doesNotContain("java.nio.file")
          .doesNotContain("java.io.File")
          .doesNotContain("java.time.")
          .doesNotContain("currentTimeMillis")
          .doesNotContain("nanoTime")
          .doesNotContain("ServiceLoader")
          .doesNotContainPattern("static (?!final)[A-Za-z<>\\[\\], ]+ [a-zA-Z_]+ *(=|;)");
    }
  }

  @ParameterizedTest(
      name = "§7.1 AC-29: {0} → INVALID_VALUE (record) / INVALID_PROFILE (requirement)")
  @ValueSource(
      strings = {
        "KIND_MISMATCH",
        "SCHEMA_VIOLATION",
        "VALUE_TYPE_MISMATCH",
        "OUT_OF_RANGE",
        "MISSING_REQUIRED_DETAIL"
      })
  void invalidValueCodes(String code) {
    ViolationCode c = ViolationCode.valueOf(code);
    assertThat(DefinitionReasonCodes.forRecord(c)).contains("INVALID_VALUE");
    assertThat(DefinitionReasonCodes.forRequirement(c)).isEqualTo("INVALID_PROFILE");
  }

  @Test
  @DisplayName("§7.1 AC-29: UNIT_MISMATCH, PLUGIN_FAILURE, INCONCLUSIVE and configuration codes")
  void otherCodes() {
    assertThat(DefinitionReasonCodes.forRecord(ViolationCode.UNIT_MISMATCH))
        .contains("UNIT_MISMATCH");
    assertThat(DefinitionReasonCodes.forRequirement(ViolationCode.UNIT_MISMATCH))
        .isEqualTo(DefinitionReasonCodes.INVALID_PROFILE);
    assertThat(DefinitionReasonCodes.forRecord(ViolationCode.PLUGIN_FAILURE))
        .contains("EXECUTION_ERROR");
    assertThat(DefinitionReasonCodes.forRecord(ViolationCode.INCONCLUSIVE))
        .contains("INCONCLUSIVE");
    for (ViolationCode c :
        List.of(
            ViolationCode.DEFINITION_ID_MISMATCH,
            ViolationCode.PLUGIN_MISMATCH,
            ViolationCode.UNRESOLVABLE_SCHEMA_REFERENCE,
            ViolationCode.NOT_FOUND)) {
      assertThat(DefinitionReasonCodes.forRecord(c)).as(c.name()).isEmpty();
    }
  }
}
