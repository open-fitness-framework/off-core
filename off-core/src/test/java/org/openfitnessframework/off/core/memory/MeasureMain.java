package org.openfitnessframework.off.core.memory;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.eval.EvaluationLimits;
import org.openfitnessframework.off.core.eval.Evaluator;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.resolve.InMemoryResolver;

/**
 * One evaluation of a measurement set in a fresh JVM (PROJ-20, "Smallest heap"): loads the folder
 * written by {@link GateSets} into an {@link InMemoryResolver}, makes one evaluation with {@link
 * EvaluationLimits#DEFAULTS}, checks the set's expected decision and prints one result line.
 *
 * <p>The class is compiled from the current checkout but runs against the off-core of the target
 * version (AC-6). It therefore uses only API that off-core 0.2.0 already has, and it finds the
 * combined call of PROJ-18 ({@code Evaluator.evaluateWithInventory}) by reflection: if the target
 * has it, one evaluation is the combined call, otherwise {@link Evaluator#evaluate}.
 *
 * <p>Output (the measuring JVM reads it, see {@link ChildProbe}):
 *
 * <ul>
 *   <li>{@code MEASURE call=combined|evaluate} before the set is loaded;
 *   <li>{@code MEASURE outcome=expected millis=<n>} and exit code 0;
 *   <li>{@code MEASURE outcome=unexpected <what>} and exit code 2 (another decision);
 *   <li>{@code MEASURE outcome=oom} and exit code 3 ({@link OutOfMemoryError});
 *   <li>{@code MEASURE outcome=exception <exception>} and exit code 4.
 * </ul>
 */
public final class MeasureMain {

  static final String COMBINED_CALL = "evaluateWithInventory";

  private MeasureMain() {}

  /**
   * Runs one evaluation.
   *
   * @param args the folder of the set and the set's name
   */
  public static void main(String[] args) {
    int exit;
    try {
      exit = run(Path.of(args[0]), MeasurementSet.valueOf(args[1]));
    } catch (OutOfMemoryError e) {
      exit = oom();
    } catch (InvocationTargetException e) {
      exit = e.getCause() instanceof OutOfMemoryError ? oom() : exception(e.getCause());
    } catch (Exception | Error e) {
      exit = exception(e);
    }
    System.out.flush();
    System.exit(exit);
  }

  private static int oom() {
    System.out.println("MEASURE outcome=oom");
    return 3;
  }

  private static int exception(@Nullable Throwable e) {
    System.out.println("MEASURE outcome=exception " + e);
    return 4;
  }

  /** Runs one evaluation and prints its result line; returns the exit code. */
  static int run(Path dir, MeasurementSet set) throws Exception {
    Method combined = combinedCall();
    System.out.println("MEASURE call=" + (combined == null ? "evaluate" : "combined"));
    System.out.flush();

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
                "https://city.example/off-evaluator", "measurement"));

    String decisionId = "https://city.example/decisions/measurement";
    Instant decidedAt = Instant.parse("2026-11-28T12:00:03Z");
    long start = System.nanoTime();
    FitnessDecision decision;
    if (combined != null) {
      Object result = combined.invoke(evaluator, request, decisionId, decidedAt);
      decision = (FitnessDecision) result.getClass().getMethod("decision").invoke(result);
    } else {
      decision = evaluator.evaluate(request, decisionId, decidedAt);
    }
    long millis = (System.nanoTime() - start) / 1_000_000;

    String unexpected = set.unexpected(decision);
    if (unexpected != null) {
      System.out.println("MEASURE outcome=unexpected " + unexpected);
      return 2;
    }
    System.out.println("MEASURE outcome=expected millis=" + millis);
    return 0;
  }

  /** The combined call of the target's {@link Evaluator}, or {@code null} before PROJ-18. */
  static @Nullable Method combinedCall() {
    try {
      return Evaluator.class.getMethod(
          COMBINED_CALL, ArtifactRef.class, String.class, Instant.class);
    } catch (NoSuchMethodException e) {
      return null;
    }
  }

  private static ArtifactRef add(InMemoryResolver.Builder builder, String id, Path file)
      throws java.io.IOException {
    byte[] bytes = Files.readAllBytes(file);
    builder.add(id, bytes);
    return new ArtifactRef(id, Digests.sha256(bytes));
  }
}
