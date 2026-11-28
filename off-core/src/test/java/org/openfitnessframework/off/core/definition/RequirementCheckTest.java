package org.openfitnessframework.off.core.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.definition.DefinitionFixtures.*;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionDefinition;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.FitnessProfile;
import org.openfitnessframework.off.core.model.Requirement;

class RequirementCheckTest {

  private static final SupportedDefinitions SET =
      set(generic(completeness()), generic(conformity()), generic(length()));

  private static final String BOOL_TRUE = "{\"type\": \"boolean\", \"value\": true}";
  private static final String SCHEMA_PARAMS =
      "{\"schema\": {\"id\": \"https://s.example.org/1\", \"digest\": {}}}";

  private static String decimal(String value, String unit) {
    return "{\"type\": \"decimal\", \"value\": \"" + value + "\", \"unit\": \"" + unit + "\"}";
  }

  private static FitnessProfile a1Like() {
    return profile(
        requirement("schema", ref(conformity()), SCHEMA_PARAMS, "eq", BOOL_TRUE),
        requirement(
            "height",
            ref(completeness()),
            "{\"attribute\": \"height\"}",
            "gte",
            decimal("0.98", UNITLESS)));
  }

  @Test
  @DisplayName("§5.2 AC-17: requirements against supported definitions give a valid profile")
  void valid() {
    Validation<CheckedProfile> result = SET.checkRequirements(a1Like());
    assertThat(result.isValid()).isTrue();
    assertThat(result.value().unsupported()).isEmpty();
    assertThat(result.value().profile()).isEqualTo(a1Like());
  }

  @Test
  @DisplayName("§5.2 AC-17: requirements with an unsupported definition are listed, not violations")
  void unsupported() {
    SupportedDefinitions set = set(generic(conformity()));
    Validation<CheckedProfile> result = set.checkRequirements(a1Like());
    assertThat(result.isValid()).isTrue();
    assertThat(result.value().unsupported().stream().map(Requirement::id))
        .containsExactly("height");
  }

  @Test
  @DisplayName("§5.2 AC-18: statement.parameters not satisfying parameterSchema → SCHEMA_VIOLATION")
  void schemaViolation() {
    FitnessProfile profile =
        profile(
            requirement("schema", ref(conformity()), SCHEMA_PARAMS, "eq", BOOL_TRUE),
            requirement(
                "height",
                ref(completeness()),
                "{\"attribute\": 7}",
                "gte",
                decimal("0.98", UNITLESS)));
    assertThat(codes(SET.checkRequirements(profile)))
        .containsExactly("SCHEMA_VIOLATION /requirements/1/statement/parameters/attribute");
  }

  @Test
  @DisplayName("§5.2 AC-19: a test definition needs expected.type boolean → VALUE_TYPE_MISMATCH")
  void testNeedsBoolean() {
    FitnessProfile profile =
        profile(
            requirement(
                "schema",
                ref(conformity()),
                SCHEMA_PARAMS,
                "eq",
                "{\"type\":" + " \"string\", \"value\": \"true\"}"));
    assertThat(codes(SET.checkRequirements(profile)))
        .containsExactly("VALUE_TYPE_MISMATCH /requirements/0/condition/expected");
  }

  @Test
  @DisplayName("§5.2 AC-19: a measurement definition needs expected.type = valueType")
  void measurementType() {
    FitnessProfile profile =
        profile(
            requirement("height", ref(completeness()), "{\"attribute\": \"h\"}", "eq", BOOL_TRUE));
    assertThat(codes(SET.checkRequirements(profile)))
        .containsExactly("VALUE_TYPE_MISMATCH /requirements/0/condition/expected");
  }

  @Test
  @DisplayName("§5.2 EC-7: integer expected for a decimal definition → VALUE_TYPE_MISMATCH")
  void noCoercion() {
    FitnessProfile profile =
        profile(
            requirement(
                "height",
                ref(completeness()),
                "{\"attribute\": \"h\"}",
                "gte",
                "{\"type\": \"integer\", \"value\": \"1\", \"unit\": \"" + UNITLESS + "\"}"));
    assertThat(codes(SET.checkRequirements(profile)))
        .containsExactly("VALUE_TYPE_MISMATCH /requirements/0/condition/expected");
  }

  @Test
  @DisplayName("§5.2 AC-19: decimal/integer expected with another unit → UNIT_MISMATCH")
  void unitMismatch() {
    FitnessProfile profile =
        profile(
            requirement(
                "height", ref(completeness()), "{\"attribute\": \"h\"}", "gte", decimal("0.98", M)),
            requirement(
                "length",
                ref(length()),
                "{}",
                "gte",
                "{\"type\": \"integer\", \"value\": \"1\", \"unit\": \"" + M + "\"}"));
    assertThat(codes(SET.checkRequirements(profile)))
        .containsExactly(
            "UNIT_MISMATCH /requirements/0/condition/expected",
            "UNIT_MISMATCH /requirements/1/condition/expected");
  }

  @Test
  @DisplayName("§5.2 AC-20: expected outside the definition's range is not a violation")
  void expectedOutsideRange() {
    FitnessProfile profile =
        profile(
            requirement(
                "height",
                ref(completeness()),
                "{\"attribute\": \"h\"}",
                "gte",
                decimal("5", UNITLESS)),
            requirement(
                "length",
                ref(length()),
                "{}",
                "gte",
                "{\"type\": \"integer\", \"value\": \"-3\", \"unit\": \"" + KM + "\"}"));
    assertThat(SET.checkRequirements(profile).isValid()).isTrue();
  }

  @Test
  @DisplayName("§5.2 AC-21: all violations over all requirements are returned → INVALID_PROFILE")
  void allViolations() {
    FitnessProfile profile =
        profile(
            requirement("schema", ref(conformity()), "{}", "ne", decimal("1", M)),
            requirement("height", ref(completeness()), "{}", "gte", decimal("0.98", M)));
    Validation<CheckedProfile> result = SET.checkRequirements(profile);
    assertThat(codes(result))
        .containsExactly(
            "VALUE_TYPE_MISMATCH /requirements/0/condition/expected",
            "SCHEMA_VIOLATION /requirements/0/statement/parameters",
            "UNIT_MISMATCH /requirements/1/condition/expected",
            "SCHEMA_VIOLATION /requirements/1/statement/parameters");
    for (Violation v : result.violations()) {
      assertThat(DefinitionReasonCodes.forRequirement(v.code())).isEqualTo("INVALID_PROFILE");
    }
  }

  @Test
  @DisplayName("§5.2 AC-22: a plug-in requirement check runs after the generic checks pass")
  void pluginRequirementCheck() {
    ArtifactRef ref = ref(completeness());
    DefinitionPlugin plugin =
        new DefinitionPlugin() {
          @Override
          public ArtifactRef definition() {
            return ref;
          }

          @Override
          public List<Violation> checkRecord(
              AssertionRecord record, AssertionDefinition definition, ReportContext context) {
            return List.of();
          }

          @Override
          public List<Violation> checkRequirement(
              Requirement requirement, AssertionDefinition definition) {
            return requirement.statement().parameters().members().containsKey("attribute")
                    && requirement.id().equals("bad")
                ? List.of(
                    new Violation(
                        ViolationCode.INVALID_VALUE,
                        "/statement/parameters/attribute",
                        "unknown attribute"))
                : List.of();
          }
        };
    SupportedDefinitions set = set(plugged(completeness(), plugin));
    FitnessProfile profile =
        profile(
            requirement("ok", ref, "{\"attribute\": \"h\"}", "gte", decimal("0.9", UNITLESS)),
            requirement("bad", ref, "{\"attribute\": \"x\"}", "gte", decimal("0.9", UNITLESS)),
            requirement("generic", ref, "{\"attribute\": \"x\"}", "gte", decimal("1", M)));
    assertThat(codes(set.checkRequirements(profile)))
        .containsExactly(
            "INVALID_VALUE /requirements/1/statement/parameters/attribute",
            "UNIT_MISMATCH /requirements/2/condition/expected");
  }

  @Test
  @DisplayName("§5.2 AC-23: the default requirement check of a plug-in finds no problem")
  void defaultRequirementCheck() {
    SupportedDefinitions set =
        set(plugged(completeness(), new HeightCompletenessPlugin(ref(completeness()))));
    assertThat(set.checkRequirements(a1Like()).isValid()).isTrue();
  }
}
