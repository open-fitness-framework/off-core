package org.openfitnessframework.off.conformance;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** {@code validate} for the seven object types (AC-14, EC-6). */
class ValidateCommandTest {

  @TempDir Path tmp;

  private Cases.Run validate(String type, byte[] object) {
    Cases.Builder builder = new Cases.Builder(tmp.resolve("case"));
    builder.input("object", builder.add("https://example.org/object", "object.json", object));
    builder.string("type", type);
    return Cases.command("validate", builder.build(), tmp.resolve("result.json"));
  }

  @ParameterizedTest(name = "AC-14: the Appendix A {0} is valid")
  @CsvSource({
    "FitnessProfile, evaluate-appendix-a, profile.json",
    "AssertionDefinition, evaluate-appendix-a, definitions/attribute-completeness-1.0.json",
    "TrustPolicy, evaluate-appendix-a, trust-policy.json",
    "EvaluationRequest, evaluate-appendix-a, request.json",
    "FitnessReport, sign-appendix-a, report-body.json",
    "FitnessReportCredential, validate-credential-as-report, report.credential.json"
  })
  void valid(String type, String sample, String path) {
    Cases.Run run = validate(type, Cases.sampleFile(sample, path));
    assertThat(run.exit()).as(run.stderr()).isZero();
    assertThat(run.text()).isEqualTo("{\"valid\":true}");
  }

  @Test
  @DisplayName("AC-14: the adapter's Appendix A decision is a valid FitnessDecision")
  void decision() {
    Cases.Run run = validate("FitnessDecision", Cases.expected("evaluate-appendix-a"));
    assertThat(run.text()).isEqualTo("{\"valid\":true}");
  }

  @ParameterizedTest(name = "AC-14: {0} that is not JSON gives INVALID_VALUE (JSON_SYNTAX, §4.1)")
  @ValueSource(
      strings = {
        "FitnessProfile",
        "AssertionDefinition",
        "TrustPolicy",
        "EvaluationRequest",
        "FitnessDecision",
        "FitnessReport",
        "FitnessReportCredential"
      })
  void defectCode(String type) {
    Cases.Run run = validate(type, "{".getBytes(StandardCharsets.UTF_8));
    assertThat(run.exit()).isZero();
    assertThat(run.text())
        .startsWith(
            "{\"errors\":[{\"code\":\"INVALID_VALUE\",\"detail\":\"JSON_SYNTAX\",\"pointer\":");
  }

  @Test
  @DisplayName("AC-14: a relative profile id gives INVALID_VALUE, never INVALID_PROFILE (§4.1)")
  void profileDefectIsNotAnEvaluationCode() {
    String profile =
        new String(Cases.sampleFile("evaluate-appendix-a", "profile.json"), StandardCharsets.UTF_8)
            .replace(
                "\"id\": \"https://profiles.example.org/building-heights\"",
                "\"id\": \"building-heights\"");
    Cases.Run run = validate("FitnessProfile", profile.getBytes(StandardCharsets.UTF_8));
    assertThat(run.text())
        .contains("\"code\":\"INVALID_VALUE\"")
        .contains("\"pointer\":\"/id\"")
        .doesNotContain("INVALID_PROFILE");
  }

  @Test
  @DisplayName("AC-14: mapped codes keep their spec reason code (INVALID_TIMESTAMP → INVALID_TIME)")
  void mappedCode() {
    String request =
        new String(Cases.sampleFile("evaluate-appendix-a", "request.json"), StandardCharsets.UTF_8)
            .replace("2026-11-28T12:00:00Z", "2026-11-28 12:00");
    Cases.Run run = validate("EvaluationRequest", request.getBytes(StandardCharsets.UTF_8));
    assertThat(run.text())
        .isEqualTo(
            "{\"errors\":[{\"code\":\"INVALID_TIME\",\"detail\":\"INVALID_TIMESTAMP\","
                + "\"pointer\":\"/evaluatedAt\"}],\"valid\":false}");
  }

  @Test
  @DisplayName("AC-14: an unknown type is exit 2")
  void unknownType() {
    Cases.Run run = validate("FitnessThing", "{}".getBytes(StandardCharsets.UTF_8));
    assertThat(run.exit()).isEqualTo(Adapter.EXIT_USAGE);
    assertThat(run.written()).isFalse();
    assertThat(run.stderr()).contains("FitnessThing");
  }

  @Test
  @DisplayName("AC-8: a type that is not a string is exit 2")
  void typeNotString() {
    Cases.Builder builder = new Cases.Builder(tmp.resolve("case"));
    builder.input("object", builder.add("https://example.org/o", "o.json", new byte[] {'{', '}'}));
    builder.input("type", "7");
    Cases.Run run = Cases.command("validate", builder.build(), tmp.resolve("result.json"));
    assertThat(run.exit()).isEqualTo(Adapter.EXIT_USAGE);
    assertThat(run.stderr()).contains("/inputs/type is not a string");
  }
}
