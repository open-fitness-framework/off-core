package org.openfitnessframework.off.core.examples;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.definition.DefinitionEntry;
import org.openfitnessframework.off.core.definition.HeightCompletenessPlugin;
import org.openfitnessframework.off.core.definition.SupportedDefinitions;
import org.openfitnessframework.off.core.eval.EvaluationLimits;
import org.openfitnessframework.off.core.eval.Evaluator;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.DecisionError;
import org.openfitnessframework.off.core.model.EvaluationStatus;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.value.Timestamps;

/**
 * Every request of every example evaluated with the PROJ-10 {@link Evaluator} and compared with the
 * documented decision (AC-10 – AC-14).
 */
class ExampleDecisionsTest {

  /** Appendix A's §7.3 definition, checked with the PROJ-7 test plug-in (AC-10). */
  private static final String APPENDIX_A_COMPLETENESS =
      "https://defs.example.org/off/attribute-completeness/1.0";

  @TestFactory
  @DisplayName("AC-10 – AC-14: each request gives the documented decision")
  Stream<DynamicNode> decisions() {
    return SpecExamples.all().stream()
        .map(example ->
            DynamicContainer.dynamicContainer(
                SpecExamples.label(example.name()), decisionTests(example)));
  }

  private static Stream<DynamicTest> decisionTests(SpecExample example) {
    List<DynamicTest> tests = new ArrayList<>();
    for (SpecExample.ExpectedDecision expected : example.decisions()) {
      Inputs inputs = Inputs.of(example, expected);
      String label = SpecExamples.decisionLabel(example.name(), inputs.requestPath());
      if (example.usesExtensions()) {
        tests.add(dynamicTest(label + " gives UNSUPPORTED_EXTENSION", () -> extension(inputs)));
      } else {
        tests.add(dynamicTest(label, () -> documented(inputs)));
        tests.add(dynamicTest(label + " (reportResources reversed)", () -> reversed(inputs)));
      }
    }
    return tests.stream();
  }

  @Test
  @DisplayName("AC-10: every request of an example has exactly one expected decision")
  void everyRequestDecided() {
    for (SpecExample example : SpecExamples.all()) {
      List<String> decided =
          example.decisions().stream()
              .map(d -> Inputs.of(example, d).requestRef().id())
              .sorted()
              .toList();
      assertThat(decided)
          .as(example.name())
          .isEqualTo(example.requests().stream().map(SpecExample.IndexEntry::id).sorted().toList());
    }
  }

  @Test
  @DisplayName("AC-14: a differing decision names the example, the request and the pointer")
  void failureMessage() {
    SpecExample example = SpecExamples.get("appendix-a");
    Inputs inputs = Inputs.of(example, example.decisions().getFirst());
    JsonObject expected = SpecExample.object(inputs.expected());
    Map<String, JsonValue> changed = new LinkedHashMap<>(expected.members());
    changed.put("result", new JsonString("NOT_FIT"));

    Optional<String> message =
        mismatch(inputs, new JsonObject(changed), inputs.evaluate(inputs.requestRef()).toJson());

    assertThat(message)
        .hasValue(
            "Appendix A §A.5: decision for the A.4 request: example appendix-a, request"
                + " https://city.example/evaluations/2026-11-28-1.json: first difference at /result");
  }

  /** AC-10, AC-11: the decision equals the documented one. */
  private static void documented(Inputs inputs) {
    FitnessDecision decision = inputs.evaluate(inputs.requestRef());
    JsonValue expected = inputs.expected();
    JsonValue actual = decision.toJson();
    boolean appendixA = inputs.example().name().equals("appendix-a");
    if (!appendixA) {
      // AC-11: guides word limitations freely; only the number of lines must match
      assertThat(decision.limitations())
          .as(inputs.where() + ": limitations")
          .hasSameSizeAs(
              SpecExample.array(SpecExample.member(SpecExample.object(expected), "limitations")));
      expected = without(expected, "limitations");
      actual = without(actual, "limitations");
    }
    Optional<String> message = mismatch(inputs, expected, actual);
    assertThat(message).as(message.orElse("")).isEmpty();
  }

  /** AC-13: reversed {@code reportResources} give the same decision except {@code request}. */
  private static void reversed(Inputs inputs) {
    FitnessDecision first = inputs.evaluate(inputs.requestRef());

    JsonObject request = SpecExample.object(inputs.example().tree(inputs.requestPath()));
    Map<String, JsonValue> members = new LinkedHashMap<>(request.members());
    List<JsonValue> resources =
        new ArrayList<>(SpecExample.array(SpecExample.member(request, "reportResources")));
    Collections.reverse(resources);
    members.put("reportResources", new JsonArray(resources));
    byte[] reordered = Jcs.write(new JsonObject(members)).value();
    ArtifactRef ref = new ArtifactRef(inputs.requestRef().id(), Digests.sha256(reordered));

    FitnessDecision second = inputs.evaluate(ref, Map.of(inputs.requestRef().id(), reordered));

    assertThat(second.request()).isEqualTo(ref);
    assertThat(
            new String(
                Jcs.write(without(second.toJson(), "request")).value(), StandardCharsets.UTF_8))
        .as(inputs.where() + ": reversed reportResources")
        .isEqualTo(
            new String(
                Jcs.write(without(first.toJson(), "request")).value(), StandardCharsets.UTF_8));
  }

  /** AC-12: a request with extensions gives UNSUPPORTED_EXTENSION, one per declared extension. */
  private static void extension(Inputs inputs) {
    FitnessDecision decision = inputs.evaluate(inputs.requestRef());
    int declared =
        SpecExample.requiredExtensions(inputs.example().tree(inputs.requestPath())).size();
    assertThat(decision.evaluationStatus()).as(inputs.where()).isEqualTo(EvaluationStatus.ERROR);
    assertThat(decision.result()).as(inputs.where()).isNull();
    assertThat(decision.errors())
        .as(inputs.where())
        .isNotEmpty()
        .hasSize(declared)
        .extracting(DecisionError::code)
        .containsOnly("UNSUPPORTED_EXTENSION");
  }

  /** The failure message of AC-14, or empty if the trees are equal. */
  static Optional<String> mismatch(Inputs inputs, JsonValue expected, JsonValue actual) {
    return JsonDiff.firstDifference(expected, actual)
        .map(pointer ->
            SpecExamples.decisionLabel(inputs.example().name(), inputs.requestPath())
                + ": "
                + inputs.where()
                + ": first difference at "
                + pointer);
  }

  private static JsonValue without(JsonValue tree, String member) {
    Map<String, JsonValue> members = new LinkedHashMap<>(SpecExample.object(tree).members());
    members.remove(member);
    return new JsonObject(members);
  }

  /** The inputs of one evaluation, taken from the expected decision (AC-10). */
  record Inputs(
      SpecExample example,
      JsonValue expected,
      ArtifactRef requestRef,
      String requestPath,
      String decisionId,
      Instant decidedAt,
      org.openfitnessframework.off.core.model.Evaluator identity) {

    static Inputs of(SpecExample example, SpecExample.ExpectedDecision decision) {
      JsonObject expected = SpecExample.object(example.tree(decision.output()));
      ArtifactRef request = ArtifactRef.read(SpecExample.member(expected, "request")).value();
      String path =
          example.index().stream()
              .filter(e -> e.ref().equals(request))
              .map(SpecExample.IndexEntry::path)
              .findFirst()
              .orElseThrow(() ->
                  new AssertionError(
                      example.name() + ": request " + request.id() + " not in artifacts.json"));
      return new Inputs(
          example,
          expected,
          request,
          path,
          SpecExample.string(SpecExample.member(expected, "id")),
          Timestamps.parse(SpecExample.member(expected, "decidedAt"), "/decidedAt").value(),
          org.openfitnessframework.off.core.model.Evaluator.read(
                  SpecExample.member(expected, "evaluator"))
              .value());
    }

    String where() {
      return "example " + example.name() + ", request " + requestRef.id();
    }

    FitnessDecision evaluate(ArtifactRef request) {
      return evaluate(request, Map.of());
    }

    /** Evaluates as AC-10 configures it; the JWS are generated and checked first (AC-6). */
    FitnessDecision evaluate(ArtifactRef request, Map<String, byte[]> extra) {
      example.jws();
      ArtifactRef policy =
          ArtifactRef.read(
                  SpecExample.member(SpecExample.object(example.tree(requestPath)), "trustPolicy"))
              .value();
      Evaluator evaluator =
          Evaluator.create(
              example.resolver(extra),
              List.of(policy),
              definitions(example),
              EvaluationLimits.DEFAULTS,
              identity);
      return evaluator.evaluate(request, decisionId, decidedAt);
    }
  }

  /** Every definition "generic only", Appendix A's attribute-completeness with the plug-in. */
  static SupportedDefinitions definitions(SpecExample example) {
    List<DefinitionEntry> entries = new ArrayList<>();
    for (SpecExample.IndexEntry entry : example.definitions()) {
      byte[] bytes = example.bytes(entry.path());
      entries.add(
          example.name().equals("appendix-a") && entry.id().equals(APPENDIX_A_COMPLETENESS)
              ? DefinitionEntry.withPlugin(
                  entry.ref(), bytes, new HeightCompletenessPlugin(entry.ref()))
              : DefinitionEntry.genericOnly(entry.ref(), bytes));
    }
    Validation<SupportedDefinitions> set = SupportedDefinitions.build(entries);
    assertThat(set.violations()).as(example.name() + ": definitions").isEmpty();
    return set.value();
  }
}
