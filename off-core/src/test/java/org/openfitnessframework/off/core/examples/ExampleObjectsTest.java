package org.openfitnessframework.off.core.examples;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.TestFactory;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.json.JsonConvertible;
import org.openfitnessframework.off.core.model.AssertionDefinition;
import org.openfitnessframework.off.core.model.EvaluationRequest;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.model.FitnessProfile;
import org.openfitnessframework.off.core.model.FitnessReportCredential;
import org.openfitnessframework.off.core.model.TrustPolicy;

/** Every OFF object of every example read with the PROJ-4/PROJ-15 readers (AC-8). */
class ExampleObjectsTest {

  /** The object kinds each example must contain. */
  private static final List<String> KINDS =
      List.of(
          "AssertionDefinition",
          "FitnessProfile",
          "TrustPolicy",
          "EvaluationRequest",
          "VerifiableCredential",
          "FitnessDecision");

  @TestFactory
  @DisplayName(
      "AC-8: every OFF object reads and round-trips (clinical trial: UNSUPPORTED_EXTENSION)")
  Stream<DynamicNode> objects() {
    return SpecExamples.all().stream()
        .map(example ->
            DynamicContainer.dynamicContainer(
                SpecExamples.label(example.name()),
                Stream.concat(
                    Stream.of(
                        dynamicTest(
                            "contains every object kind",
                            () ->
                                assertThat(
                                        example.objectPaths().stream()
                                            .map(p -> SpecExample.type(example.tree(p)))
                                            .toList())
                                    .as(example.name())
                                    .containsAll(KINDS))),
                    example.objectPaths().stream()
                        .map(path -> dynamicTest(path, () -> check(example, path))))));
  }

  private static void check(SpecExample example, String path) {
    String type = Objects.requireNonNull(SpecExample.type(example.tree(path)), path + ": no type");
    Validation<? extends JsonConvertible> read = read(type, example.bytes(path));
    String where = "example " + example.name() + ": " + path;
    if (example.usesExtensions() && !"AssertionDefinition".equals(type)) {
      // Clinical trial (AC-8): declares or uses E1/E2/E4 → only UNSUPPORTED_EXTENSION
      assertThat(read.isValid()).as(where + " must be rejected").isFalse();
      assertThat(read.violations())
          .as(where)
          .isNotEmpty()
          .extracting(Violation::code)
          .containsOnly(ViolationCode.UNSUPPORTED_EXTENSION);
      return;
    }
    assertThat(read.violations()).as(where).isEmpty();
    assertThat(new String(Jcs.write(read.value()).value(), StandardCharsets.UTF_8))
        .as(where + " round trip")
        .isEqualTo(new String(Jcs.write(example.tree(path)).value(), StandardCharsets.UTF_8));
  }

  private static Validation<? extends JsonConvertible> read(String type, byte[] bytes) {
    return switch (Objects.requireNonNull(type, "object without type")) {
      case "AssertionDefinition" -> AssertionDefinition.read(bytes);
      case "FitnessProfile" -> FitnessProfile.read(bytes);
      case "TrustPolicy" -> TrustPolicy.read(bytes);
      case "EvaluationRequest" -> EvaluationRequest.read(bytes);
      case "VerifiableCredential" -> FitnessReportCredential.read(bytes);
      case "FitnessDecision" -> FitnessDecision.read(bytes);
      default -> throw new AssertionError("unknown object type " + type);
    };
  }
}
