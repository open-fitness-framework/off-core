package org.openfitnessframework.off.core.memory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Set;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.eval.EvaluationLimits;
import org.openfitnessframework.off.core.eval.EvaluationResult;
import org.openfitnessframework.off.core.eval.Evaluator;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.resolve.InMemoryResolver;

/**
 * One evaluation of a gate set in a fresh JVM (PROJ-18, "One evaluation"): loads the folder written
 * by {@link GateSets} into an {@link InMemoryResolver}, makes one combined call with {@link
 * EvaluationLimits#DEFAULTS} and prints the decision's status and result. The heap then holds the
 * resolver with the request, profile, policy and all reports and no other copy of the test data.
 */
public final class GateMain {

  private GateMain() {}

  /**
   * Runs one evaluation.
   *
   * @param args the folder of the set
   * @throws Exception if a file cannot be read
   */
  public static void main(String[] args) throws Exception {
    Path dir = Path.of(args[0]);
    InMemoryResolver.Builder builder = InMemoryResolver.builder();
    ArtifactRef policy = add(builder, GateSets.POLICY_ID, dir.resolve("policy.json"));
    add(builder, GateSets.PROFILE_ID, dir.resolve("profile.json"));
    ArtifactRef request = add(builder, GateSets.REQUEST_ID, dir.resolve("request.json"));
    for (int n = 0; n < GateSets.REPORTS; n++) {
      add(builder, GateSets.reportId(n), dir.resolve(GateSets.reportFile(n)));
    }
    Evaluator evaluator =
        Evaluator.create(
            builder.build(),
            Set.of(policy),
            GateSets.definitions(),
            EvaluationLimits.DEFAULTS,
            new org.openfitnessframework.off.core.model.Evaluator(
                "https://city.example/off-evaluator", "0.3.0"));
    long start = System.nanoTime();
    EvaluationResult result =
        evaluator.evaluateWithInventory(
            request, "https://city.example/decisions/gate", Instant.parse("2026-11-28T12:00:03Z"));
    long millis = (System.nanoTime() - start) / 1_000_000;
    FitnessDecision decision = result.decision();
    System.out.println(
        "GATE status="
            + decision.evaluationStatus().specName()
            + " result="
            + (decision.result() == null ? "none" : decision.result().specName())
            + " inventory="
            + result.inventory().map(i -> String.valueOf(i.size())).orElse("none")
            + " errors="
            + decision.errors()
            + " millis="
            + millis);
    if (decision.result() != org.openfitnessframework.off.core.model.DecisionResult.FIT) {
      // diagnostics for a failing gate: the first requirement result and inventory entry
      decision.requirementResults().stream()
          .findFirst()
          .ifPresent(r ->
              System.out.println(
                  "GATE first requirement: "
                      + r.outcome()
                      + " "
                      + r.reasons()
                      + " "
                      + r.excludedTrace().stream().limit(3).toList()));
      result
          .inventory()
          .flatMap(i -> i.stream().findFirst())
          .ifPresent(e -> System.out.println("GATE first entry: " + e));
    }
  }

  private static ArtifactRef add(InMemoryResolver.Builder builder, String id, Path file)
      throws java.io.IOException {
    byte[] bytes = Files.readAllBytes(file);
    builder.add(id, bytes);
    return new ArtifactRef(id, Digests.sha256(bytes));
  }
}
