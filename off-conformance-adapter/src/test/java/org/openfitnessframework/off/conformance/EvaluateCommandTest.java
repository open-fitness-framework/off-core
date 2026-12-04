package org.openfitnessframework.off.conformance;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.jose.SoftwareSigner;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.FitnessReport;
import org.openfitnessframework.off.core.produce.ReportIssuer;

/** {@code evaluate} (AC-9 – AC-11, AC-17, AC-23, EC-3, EC-4). */
class EvaluateCommandTest {

  private static final String SAMPLE = "evaluate-appendix-a";
  private static final String COMPLETENESS = "definitions/attribute-completeness-1.0.json";
  private static final String SCHEMA = "definitions/schema-conformity-1.0.json";

  @TempDir Path tmp;

  /** Appendix A without the request; the caller adds request and inputs. */
  private Cases.Builder appendixA() {
    Cases.Builder builder = new Cases.Builder(tmp.resolve("case"));
    builder.addSample(SAMPLE, Cases.POLICY_ID, "trust-policy.json");
    builder.addSample(SAMPLE, Cases.PROFILE_ID, "profile.json");
    builder.addSample(SAMPLE, Cases.REPORT_ID, "report.jwt");
    return builder;
  }

  private String definitions(Cases.Builder builder) {
    return "["
        + builder.addSample(SAMPLE, Cases.COMPLETENESS_ID, COMPLETENESS)
        + ","
        + builder.addSample(SAMPLE, Cases.SCHEMA_ID, SCHEMA)
        + "]";
  }

  private Cases.Run evaluate(Path dir) {
    return Cases.command("evaluate", dir, tmp.resolve("decision.json"));
  }

  private static String json(Cases.Run run) {
    assertThat(run.exit()).as(run.stderr()).isZero();
    assertThat(run.stdout()).isEmpty();
    return run.text();
  }

  @Test
  @DisplayName("AC-9: explicit authorizedTrustPolicies give the same decision as the default")
  void authorizedPolicies() {
    Cases.Builder builder = appendixA();
    String policy = Cases.ref(Cases.POLICY_ID, Cases.sampleFile(SAMPLE, "trust-policy.json"));
    builder.input("request", builder.addSample(SAMPLE, Cases.REQUEST_ID, "request.json"));
    builder.input("authorizedTrustPolicies", "[" + policy + "]");
    builder.input("supportedDefinitions", definitions(builder));

    assertThat(json(evaluate(builder.build())))
        .isEqualTo(new String(Cases.expected(SAMPLE), StandardCharsets.UTF_8));
  }

  @Test
  @DisplayName("AC-9: a policy other than the request's is not authorized (evaluation error)")
  void otherPolicy() {
    Cases.Builder builder = appendixA();
    byte[] other = "{\"other\":true}".getBytes(StandardCharsets.UTF_8);
    builder.input("request", builder.addSample(SAMPLE, Cases.REQUEST_ID, "request.json"));
    builder.input(
        "authorizedTrustPolicies",
        "[" + builder.add("https://city.example/policies/other.json", "other.json", other) + "]");

    String decision = json(evaluate(builder.build()));
    assertThat(decision).contains("\"evaluationStatus\":\"error\"").contains("POLICY_UNAVAILABLE");
  }

  /** AC-23: the members of a decision that the off-conformance runner checks on every decision. */
  private static void assertRunnerMembers(String decision, String requestRef) {
    JsonObject object =
        (JsonObject) OffJson.parse(decision.getBytes(StandardCharsets.UTF_8)).value();
    assertThat(object.members().get("type")).isEqualTo(new JsonString("FitnessDecision"));
    assertThat(object.members().get("specVersion")).isEqualTo(new JsonString("0.3-draft"));
    assertThat(object.members().get("request"))
        .isEqualTo(OffJson.parse(requestRef.getBytes(StandardCharsets.UTF_8)).value());
  }

  @Test
  @DisplayName("AC-23: a completed decision has type, specVersion and the case's request")
  void runnerMembersCompleted() {
    Cases.Builder builder = appendixA();
    String request = builder.addSample(SAMPLE, Cases.REQUEST_ID, "request.json");
    builder.input("request", request);
    builder.input("supportedDefinitions", definitions(builder));

    String decision = json(evaluate(builder.build()));
    assertThat(decision).contains("\"evaluationStatus\":\"completed\"");
    assertRunnerMembers(decision, request);
  }

  @Test
  @DisplayName("AC-23: an evaluation error has type, specVersion and the case's request")
  void runnerMembersError() {
    Cases.Builder builder = appendixA();
    byte[] other = "{\"other\":true}".getBytes(StandardCharsets.UTF_8);
    String request = builder.addSample(SAMPLE, Cases.REQUEST_ID, "request.json");
    builder.input("request", request);
    builder.input(
        "authorizedTrustPolicies",
        "[" + builder.add("https://city.example/policies/other.json", "other.json", other) + "]");

    String decision = json(evaluate(builder.build()));
    assertThat(decision).contains("\"evaluationStatus\":\"error\"");
    assertRunnerMembers(decision, request);
  }

  @Test
  @DisplayName("AC-17: definitions not listed are unsupported (UNSUPPORTED_DEFINITION)")
  void definitionsNotListed() {
    Cases.Builder builder = appendixA();
    builder.input("request", builder.addSample(SAMPLE, Cases.REQUEST_ID, "request.json"));
    builder.input(
        "supportedDefinitions", "[" + builder.addSample(SAMPLE, Cases.SCHEMA_ID, SCHEMA) + "]");

    String decision = json(evaluate(builder.build()));
    assertThat(decision)
        .contains("\"result\":\"NOT_ASSESSABLE\"")
        .contains("UNSUPPORTED_DEFINITION")
        .contains("\"outcome\":\"PASS\"");
  }

  @Test
  @DisplayName("AC-17: without supportedDefinitions every requirement is unsupported")
  void noDefinitions() {
    Cases.Builder builder = appendixA();
    builder.input("request", builder.addSample(SAMPLE, Cases.REQUEST_ID, "request.json"));

    String decision = json(evaluate(builder.build()));
    assertThat(decision).contains("\"result\":\"NOT_ASSESSABLE\"").doesNotContain("\"PASS\"");
  }

  @Test
  @DisplayName("AC-17, AC-18: the §7.3 plug-in excludes a record whose value does not match")
  void pluginRuns() {
    // the Appendix A report with presentRecords 986 instead of 987, signed again with the TEST key
    String body =
        new String(Cases.sampleFile("sign-appendix-a", "report-body.json"), StandardCharsets.UTF_8)
            .replace("\"presentRecords\": \"987\"", "\"presentRecords\": \"986\"");
    FitnessReport report = FitnessReport.read(body.getBytes(StandardCharsets.UTF_8)).value();
    SoftwareSigner signer =
        SoftwareSigner.fromJwk(
            new String(
                Cases.sampleFile("sign-appendix-a", "keys/TEST-ONLY-issuer.private.jwk.json"),
                StandardCharsets.UTF_8));
    byte[] jws =
        ReportIssuer.issue(
                report,
                "https://validator.example/reports/2026-0042",
                "https://validator.example/issuer",
                Instant.parse("2026-11-02T10:00:00Z"),
                null,
                signer,
                "https://validator.example/issuer#key-1",
                Cases.REPORT_ID)
            .value()
            .jws();
    String request =
        new String(Cases.sampleFile(SAMPLE, "request.json"), StandardCharsets.UTF_8)
            .replace(
                "10dd40e06dfc207989a7ecb16e681f2ddd0b90576793fe47c860ecbf29690f11",
                Digests.sha256(jws).value());

    Cases.Builder builder = new Cases.Builder(tmp.resolve("case"));
    builder.addSample(SAMPLE, Cases.POLICY_ID, "trust-policy.json");
    builder.addSample(SAMPLE, Cases.PROFILE_ID, "profile.json");
    builder.add(Cases.REPORT_ID, "report.jwt", jws);
    builder.input(
        "request",
        builder.add(Cases.REQUEST_ID, "request.json", request.getBytes(StandardCharsets.UTF_8)));
    builder.input("supportedDefinitions", definitions(builder));

    String decision = json(evaluate(builder.build()));
    assertThat(decision)
        .contains("\"result\":\"NOT_ASSESSABLE\"")
        .contains("\"assertion\":\"heightCompleteness\"")
        .contains("INVALID_VALUE");
  }

  @Test
  @DisplayName("AC-11: an unreadable request gives an error decision at 1970-01-01T00:00:00Z")
  void unreadableRequest() {
    Cases.Builder builder = appendixA();
    byte[] request = "{\"type\":\"EvaluationRequest\"".getBytes(StandardCharsets.UTF_8);
    builder.input("request", builder.add(Cases.REQUEST_ID, "request.json", request));

    String decision = json(evaluate(builder.build()));
    assertThat(decision)
        .contains("\"decidedAt\":\"1970-01-01T00:00:00Z\"")
        .contains("\"evaluationStatus\":\"error\"")
        .contains("\"code\":\"INVALID_REQUEST\"")
        .contains("\"id\":\"urn:off-core:decision:" + Digests.sha256(request).value() + "\"");
  }

  @Test
  @DisplayName("AC-11: an unreadable request with authorized policies is an error decision too")
  void unreadableRequestWithPolicies() {
    Cases.Builder builder = appendixA();
    byte[] request = "[]".getBytes(StandardCharsets.UTF_8);
    String policy = Cases.ref(Cases.POLICY_ID, Cases.sampleFile(SAMPLE, "trust-policy.json"));
    builder.input("request", builder.add(Cases.REQUEST_ID, "request.json", request));
    builder.input("authorizedTrustPolicies", "[" + policy + "]");

    assertThat(json(evaluate(builder.build())))
        .contains("\"decidedAt\":\"1970-01-01T00:00:00Z\"")
        .contains("INVALID_REQUEST");
  }

  @Test
  @DisplayName("AC-11: an invalid request with a valid evaluatedAt is decided at that instant")
  void invalidRequestKeepsEvaluatedAt() {
    Cases.Builder builder = appendixA();
    byte[] request =
        "{\"type\":\"EvaluationRequest\",\"evaluatedAt\":\"2026-11-28T12:00:00Z\"}"
            .getBytes(StandardCharsets.UTF_8);
    builder.input("request", builder.add(Cases.REQUEST_ID, "request.json", request));

    assertThat(json(evaluate(builder.build())))
        .contains("\"decidedAt\":\"2026-11-28T12:00:00Z\"")
        .contains("\"evaluationStatus\":\"error\"")
        .contains("INVALID_REQUEST");
  }

  @Test
  @DisplayName("AC-11: an invalid request with an invalid evaluatedAt is decided at 1970-01-01")
  void invalidRequestWithInvalidEvaluatedAt() {
    Cases.Builder builder = appendixA();
    byte[] request =
        "{\"type\":\"EvaluationRequest\",\"evaluatedAt\":\"2026-11-28T12:00:00.5Z\"}"
            .getBytes(StandardCharsets.UTF_8);
    builder.input("request", builder.add(Cases.REQUEST_ID, "request.json", request));

    assertThat(json(evaluate(builder.build())))
        .contains("\"decidedAt\":\"1970-01-01T00:00:00Z\"")
        .contains("INVALID_REQUEST");
  }

  @Test
  @DisplayName("EC-4: a request pinning a profile missing from the index gives INVALID_PROFILE")
  void profileMissing() {
    Cases.Builder builder = new Cases.Builder(tmp.resolve("case"));
    builder.addSample(SAMPLE, Cases.POLICY_ID, "trust-policy.json");
    builder.addSample(SAMPLE, Cases.REPORT_ID, "report.jwt");
    builder.input("request", builder.addSample(SAMPLE, Cases.REQUEST_ID, "request.json"));

    String decision = json(evaluate(builder.build()));
    assertThat(decision)
        .contains("\"evaluationStatus\":\"error\"")
        .contains("\"code\":\"INVALID_PROFILE\"")
        .contains("\"decidedAt\":\"2026-11-28T12:00:00Z\"");
  }

  /**
   * A case at {@code dir} whose request pins a profile ({@code policy=false}) or policy missing.
   */
  private Path missingArtifact(Path dir, boolean policy) {
    Cases.Builder builder = new Cases.Builder(dir);
    if (!policy) {
      builder.addSample(SAMPLE, Cases.POLICY_ID, "trust-policy.json");
    } else {
      builder.addSample(SAMPLE, Cases.PROFILE_ID, "profile.json");
    }
    builder.addSample(SAMPLE, Cases.REPORT_ID, "report.jwt");
    builder.input("request", builder.addSample(SAMPLE, Cases.REQUEST_ID, "request.json"));
    return builder.build();
  }

  @ParameterizedTest(name = "policy missing: {0}")
  @ValueSource(booleans = {false, true})
  @DisplayName("AC-10/AC-21: an error decision has no local path and the same bytes anywhere")
  void missingArtifactIsLocationIndependent(boolean policy) {
    Path a = missingArtifact(tmp.resolve("a").resolve("case"), policy);
    Path b = missingArtifact(tmp.resolve("b").resolve("deeper").resolve("case"), policy);

    Cases.Run first = Cases.command("evaluate", a, tmp.resolve("a.json"));
    Cases.Run second = Cases.command("evaluate", b, tmp.resolve("b.json"));

    String decision = json(first);
    json(second);
    assertThat(decision)
        .contains("\"evaluationStatus\":\"error\"")
        .contains(policy ? "POLICY_UNAVAILABLE" : "INVALID_PROFILE")
        .contains(CaseDirectory.NOT_IN_INDEX)
        .doesNotContain(tmp.toString())
        .doesNotContain(tmp.toAbsolutePath().toString());
    assertThat(second.result()).isEqualTo(first.result());
  }

  @Test
  @DisplayName("EC-3: authorizedTrustPolicies [] is exit 2")
  void emptyPolicies() {
    Cases.Builder builder = appendixA();
    builder.input("request", builder.addSample(SAMPLE, Cases.REQUEST_ID, "request.json"));
    builder.input("authorizedTrustPolicies", "[]");

    Cases.Run run = evaluate(builder.build());
    assertThat(run.exit()).isEqualTo(Adapter.EXIT_USAGE);
    assertThat(run.written()).isFalse();
    assertThat(run.stderr()).contains("authorizedTrustPolicies");
  }

  @Test
  @DisplayName("AC-3: an authorized policy not in the index is exit 2")
  void policyNotInIndex() {
    Cases.Builder builder = appendixA();
    builder.input("request", builder.addSample(SAMPLE, Cases.REQUEST_ID, "request.json"));
    builder.input(
        "authorizedTrustPolicies", "[" + Cases.ref(Cases.POLICY_ID, "11".repeat(32)) + "]");

    Cases.Run run = evaluate(builder.build());
    assertThat(run.exit()).isEqualTo(Adapter.EXIT_USAGE);
    assertThat(run.stderr()).contains("/inputs/authorizedTrustPolicies/0");
  }

  @Test
  @DisplayName("AC-8: authorizedTrustPolicies that is not an array is exit 2")
  void policiesNotArray() {
    Cases.Builder builder = appendixA();
    builder.input("request", builder.addSample(SAMPLE, Cases.REQUEST_ID, "request.json"));
    builder.input("authorizedTrustPolicies", "{}");

    Cases.Run run = evaluate(builder.build());
    assertThat(run.exit()).isEqualTo(Adapter.EXIT_USAGE);
    assertThat(run.stderr()).contains("is not an array");
  }

  @Test
  @DisplayName("AC-3: a request not in the index is exit 2 (AC-3 before AC-11)")
  void requestNotInIndex() {
    Cases.Builder builder = appendixA();
    builder.input("request", Cases.ref(Cases.REQUEST_ID, "22".repeat(32)));

    Cases.Run run = evaluate(builder.build());
    assertThat(run.exit()).isEqualTo(Adapter.EXIT_USAGE);
    assertThat(run.stderr()).contains("/inputs/request");
  }

  @Test
  @DisplayName("AC-3: a listed definition not in the index is exit 2")
  void definitionNotInIndex() {
    Cases.Builder builder = appendixA();
    builder.input("request", builder.addSample(SAMPLE, Cases.REQUEST_ID, "request.json"));
    builder.input("supportedDefinitions", "[" + Cases.ref(Cases.SCHEMA_ID, "33".repeat(32)) + "]");

    Cases.Run run = evaluate(builder.build());
    assertThat(run.exit()).isEqualTo(Adapter.EXIT_USAGE);
    assertThat(run.stderr()).contains("/inputs/supportedDefinitions/0");
  }

  @Test
  @DisplayName("AC-8: an invalid listed definition is exit 2 with the violations on stderr")
  void invalidDefinition() {
    Cases.Builder builder = appendixA();
    byte[] definition = "{\"type\":\"AssertionDefinition\"}".getBytes(StandardCharsets.UTF_8);
    builder.input("request", builder.addSample(SAMPLE, Cases.REQUEST_ID, "request.json"));
    builder.input(
        "supportedDefinitions", "[" + builder.add(Cases.SCHEMA_ID, "d.json", definition) + "]");

    Cases.Run run = evaluate(builder.build());
    assertThat(run.exit()).isEqualTo(Adapter.EXIT_USAGE);
    assertThat(run.stderr()).contains("supportedDefinitions").contains("MISSING_MEMBER");
  }
}
