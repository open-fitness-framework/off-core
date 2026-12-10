package org.openfitnessframework.off.core.examples;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.eval.EvaluationLimits;
import org.openfitnessframework.off.core.eval.EvaluationResult;
import org.openfitnessframework.off.core.eval.Evaluator;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.FitnessDecision;

/**
 * PROJ-19 AC-2 / AC-5: every request of every specification example (PROJ-12) evaluated with and
 * without an evidence-set statement; the decisions differ only in the first {@code limitations}
 * line.
 */
class ExampleStatementTest {

  private static final String STATEMENT =
      "Discovered evidence set: every report on the asset found in the OFF Catalogue.";

  @TestFactory
  @DisplayName("PROJ-19 AC-2 / AC-5: with a statement only the first limitations line differs")
  Stream<DynamicNode> examples() {
    return SpecExamples.all().stream()
        .map(example ->
            DynamicContainer.dynamicContainer(SpecExamples.label(example.name()), tests(example)));
  }

  private static Stream<DynamicTest> tests(SpecExample example) {
    List<DynamicTest> tests = new ArrayList<>();
    for (SpecExample.ExpectedDecision expected : example.decisions()) {
      ExampleDecisionsTest.Inputs inputs = ExampleDecisionsTest.Inputs.of(example, expected);
      tests.add(
          dynamicTest(
              SpecExamples.decisionLabel(example.name(), inputs.requestPath()),
              () -> compare(inputs)));
    }
    return tests.stream();
  }

  private static void compare(ExampleDecisionsTest.Inputs inputs) {
    inputs.example().jws();
    Evaluator evaluator = evaluator(inputs);
    ArtifactRef ref = inputs.requestRef();
    FitnessDecision without = evaluator.evaluate(ref, inputs.decisionId(), inputs.decidedAt());
    FitnessDecision with =
        evaluator.evaluate(ref, inputs.decisionId(), inputs.decidedAt(), STATEMENT);
    assertThat(without.limitations().getFirst()).isEqualTo(Evaluator.SUBMITTED_ONLY);
    assertThat(with.limitations().getFirst()).isEqualTo(STATEMENT);
    List<String> restored = new ArrayList<>(with.limitations());
    restored.set(0, Evaluator.SUBMITTED_ONLY);
    FitnessDecision back =
        new FitnessDecision(
            with.id(),
            with.request(),
            with.evaluator(),
            with.decidedAt(),
            with.evaluationStatus(),
            with.result(),
            with.requirementResults(),
            with.errors(),
            restored);
    assertThat(Jcs.write(back).value()).as(inputs.where()).isEqualTo(Jcs.write(without).value());

    EvaluationResult combined =
        evaluator.evaluateWithInventory(ref, inputs.decisionId(), inputs.decidedAt(), STATEMENT);
    assertThat(Jcs.write(combined.decision()).value()).isEqualTo(Jcs.write(with).value());
    assertThat(combined.inventory())
        .isEqualTo(
            evaluator
                .evaluateWithInventory(ref, inputs.decisionId(), inputs.decidedAt())
                .inventory());
  }

  private static Evaluator evaluator(ExampleDecisionsTest.Inputs inputs) {
    SpecExample example = inputs.example();
    ArtifactRef policy =
        ArtifactRef.read(
                SpecExample.member(
                    SpecExample.object(example.tree(inputs.requestPath())), "trustPolicy"))
            .value();
    return Evaluator.create(
        example.resolver(Map.of()),
        List.of(policy),
        ExampleDecisionsTest.definitions(example),
        EvaluationLimits.DEFAULTS,
        inputs.identity());
  }
}
