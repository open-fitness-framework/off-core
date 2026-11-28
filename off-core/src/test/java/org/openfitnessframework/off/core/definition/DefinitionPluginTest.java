package org.openfitnessframework.off.core.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openfitnessframework.off.core.definition.DefinitionFixtures.*;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionDefinition;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.FitnessProfile;
import org.openfitnessframework.off.core.model.Requirement;

class DefinitionPluginTest {

  /** A plug-in for the completeness fixture whose results come from suppliers. */
  static DefinitionPlugin plugin(
      Supplier<List<Violation>> record, Supplier<List<Violation>> requirement) {
    ArtifactRef ref = ref(completeness());
    return new DefinitionPlugin() {
      @Override
      public ArtifactRef definition() {
        return ref;
      }

      @Override
      public List<Violation> checkRecord(
          AssertionRecord r, AssertionDefinition definition, ReportContext context) {
        return record.get();
      }

      @Override
      public List<Violation> checkRequirement(Requirement r, AssertionDefinition definition) {
        return requirement.get();
      }
    };
  }

  static RecordCheck checkRecord(Supplier<List<Violation>> result) {
    SupportedDefinitions set = set(plugged(completeness(), plugin(result, List::of)));
    return set.checkRecord(record(completenessRecord()), context());
  }

  static List<String> checkRequirement(Supplier<List<Violation>> result) {
    SupportedDefinitions set = set(plugged(completeness(), plugin(List::of, result)));
    FitnessProfile profile =
        profile(
            requirement(
                "height",
                ref(completeness()),
                "{\"attribute\": \"height\"}",
                "gte",
                "{\"type\": \"decimal\", \"value\": \"0.98\", \"unit\": \"" + UNITLESS + "\"}"));
    return codes(set.checkRequirements(profile));
  }

  static Violation problem(ViolationCode code, String pointer) {
    return new Violation(code, pointer, "plug-in problem");
  }

  @Test
  @DisplayName("§7.1 AC-23: the interface declares one ArtifactRef and two problem-list checks")
  void interfaceShape() {
    List<String> methods =
        Arrays.stream(DefinitionPlugin.class.getDeclaredMethods())
            .filter(m -> !Modifier.isStatic(m.getModifiers()))
            .map(Method::getName)
            .sorted()
            .toList();
    assertThat(methods).containsExactly("checkRecord", "checkRequirement", "definition");
  }

  @Test
  @DisplayName("§7.1 AC-26: a plug-in can only return problems, never outcomes or decisions")
  void onlyProblems() {
    for (Method m : DefinitionPlugin.class.getDeclaredMethods()) {
      if (m.getName().startsWith("check")) {
        assertThat(m.getReturnType()).isEqualTo(List.class);
        assertThat(m.getGenericReturnType().getTypeName())
            .isEqualTo("java.util.List<org.openfitnessframework.off.core.Violation>");
      }
    }
    // all inputs are immutable records
    assertThat(AssertionRecord.class.isRecord()).isTrue();
    assertThat(AssertionDefinition.class.isRecord()).isTrue();
    assertThat(Requirement.class.isRecord()).isTrue();
    assertThat(ReportContext.class.isRecord()).isTrue();
    assertThatThrownBy(() -> context().evidence().clear())
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  @DisplayName("§7.1 AC-24: allowed record codes INVALID_VALUE, UNIT_MISMATCH, INCONCLUSIVE")
  void allowedRecordCodes() {
    RecordCheck result =
        checkRecord(() ->
            List.of(
                problem(ViolationCode.UNIT_MISMATCH, "/value/unit"),
                problem(ViolationCode.INVALID_VALUE, "/details/presentRecords"),
                problem(ViolationCode.INCONCLUSIVE, "")));
    assertThat(codes(result))
        .containsExactly(
            "INCONCLUSIVE ", "INVALID_VALUE /details/presentRecords", "UNIT_MISMATCH /value/unit");
  }

  @Test
  @DisplayName("§7.1 EC-9: a plug-in INCONCLUSIVE excludes the record with INCONCLUSIVE")
  void inconclusive() {
    RecordCheck result = checkRecord(() -> List.of(problem(ViolationCode.INCONCLUSIVE, "/value")));
    assertThat(result).isInstanceOf(RecordCheck.Excluded.class);
    assertThat(DefinitionReasonCodes.forRecord(result.problems().get(0).code()))
        .contains("INCONCLUSIVE");
  }

  @Test
  @DisplayName("§7.1 EC-8: a plug-in returning no problem leaves the record consistent")
  void emptyList() {
    assertThat(checkRecord(List::of)).isInstanceOf(RecordCheck.Consistent.class);
  }

  @Test
  @DisplayName("§7.1 AC-25: a throwing record plug-in → PLUGIN_FAILURE naming ref and class")
  void recordThrows() {
    RecordCheck result =
        checkRecord(() -> {
          throw new IllegalStateException("boom");
        });
    assertThat(codes(result)).containsExactly("PLUGIN_FAILURE ");
    String message = result.problems().get(0).message();
    assertThat(message)
        .contains(COMPLETENESS_ID)
        .contains(ref(completeness()).digest().value())
        .contains("java.lang.IllegalStateException");
    assertThat(DefinitionReasonCodes.forRecord(ViolationCode.PLUGIN_FAILURE))
        .contains("EXECUTION_ERROR");
  }

  @Test
  @DisplayName("§7.1 AC-25: a record problem with another code → PLUGIN_FAILURE")
  void recordWrongCode() {
    assertThat(codes(checkRecord(() -> List.of(problem(ViolationCode.KIND_MISMATCH, "/kind")))))
        .containsExactly("PLUGIN_FAILURE ");
  }

  @Test
  @DisplayName("§7.1 AC-25: a record problem pointing outside the record → PLUGIN_FAILURE")
  void recordPointerOutside() {
    for (String pointer :
        List.of("/nothing", "/value/x/y", "/evidence/0", "/details/presentRecords/0", "/kind/a")) {
      assertThat(codes(checkRecord(() -> List.of(problem(ViolationCode.INVALID_VALUE, pointer)))))
          .as(pointer)
          .containsExactly("PLUGIN_FAILURE ");
    }
  }

  @Test
  @DisplayName("§7.1 AC-25: null list or null problem → PLUGIN_FAILURE")
  void nulls() {
    assertThat(codes(checkRecord(() -> nullList()))).containsExactly("PLUGIN_FAILURE ");
    assertThat(codes(checkRecord(() -> Arrays.asList(nullProblem(), nullProblem()))))
        .containsExactly("PLUGIN_FAILURE ");
  }

  @Test
  @DisplayName("§7.1 EC-10: StackOverflowError → PLUGIN_FAILURE; OutOfMemoryError is not caught")
  void errors() {
    assertThat(
            codes(
                checkRecord(() -> {
                  throw new StackOverflowError();
                })))
        .containsExactly("PLUGIN_FAILURE ");
    assertThat(
            codes(
                checkRecord(() -> {
                  throw new AssertionError("x");
                })))
        .containsExactly("PLUGIN_FAILURE ");
    assertThatThrownBy(() ->
            checkRecord(() -> {
              throw new OutOfMemoryError("test");
            }))
        .isInstanceOf(OutOfMemoryError.class);
  }

  @Test
  @DisplayName("§5.2 AC-24: allowed requirement codes INVALID_VALUE, UNIT_MISMATCH, prefixed")
  void allowedRequirementCodes() {
    assertThat(
            checkRequirement(() ->
                List.of(
                    problem(ViolationCode.UNIT_MISMATCH, "/condition/expected/unit"),
                    problem(ViolationCode.INVALID_VALUE, ""))))
        .containsExactly(
            "INVALID_VALUE /requirements/0",
            "UNIT_MISMATCH /requirements/0/condition/expected/unit");
  }

  @Test
  @DisplayName(
      "§5.2 AC-25: a failing requirement plug-in makes the profile invalid: PLUGIN_FAILURE")
  void requirementFailures() {
    assertThat(
            checkRequirement(() -> {
              throw new IllegalArgumentException();
            }))
        .containsExactly("PLUGIN_FAILURE /requirements/0");
    assertThat(checkRequirement(() -> List.of(problem(ViolationCode.INCONCLUSIVE, ""))))
        .containsExactly("PLUGIN_FAILURE /requirements/0");
    assertThat(checkRequirement(() -> List.of(problem(ViolationCode.INVALID_VALUE, "/value"))))
        .containsExactly("PLUGIN_FAILURE /requirements/0");
    assertThat(DefinitionReasonCodes.forRequirement(ViolationCode.PLUGIN_FAILURE))
        .isEqualTo("INVALID_PROFILE");
  }

  @SuppressWarnings("NullAway")
  private static List<Violation> nullList() {
    return null;
  }

  @SuppressWarnings("NullAway")
  private static Violation nullProblem() {
    return null;
  }
}
