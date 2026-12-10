package org.openfitnessframework.off.core.memory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The memory measurement run (PROJ-20): for each set, generates it at test time (AC-4), searches
 * the smallest heap at which one evaluation completes in a fresh JVM of the target version, and
 * prints one Markdown row (AC-1). Not a test: neither Surefire nor Failsafe runs it, so it is not
 * part of {@code ./mvnw -B verify} (AC-5). Started by {@code .github/scripts/measure-memory}, which
 * builds the target version and passes its class path.
 *
 * <p>Exit code 0 if the run passes, 1 if it fails (AC-2, AC-3, EC-4), 2 for wrong inputs (EC-3).
 */
public final class MemoryMeasurement {

  /** Resolved bytes of a set (PROJ-18 "Test sets"). */
  static final long MIN_TOTAL = 250L * MeasurementTable.MIB;

  static final long MAX_TOTAL = 256L * MeasurementTable.MIB;

  private MemoryMeasurement() {}

  /**
   * Runs the measurement.
   *
   * @param args see {@link MeasurementInputs#USAGE}
   * @throws Exception if generating a set or starting a child fails
   */
  public static void main(String[] args) throws Exception {
    MeasurementInputs inputs;
    try {
      inputs = MeasurementInputs.parse(args);
    } catch (IllegalArgumentException e) {
      System.err.println("measure-memory: " + e.getMessage());
      System.err.println(MeasurementInputs.USAGE);
      System.exit(2);
      return;
    }
    if (inputs.checkOnly()) {
      System.err.println("measure-memory: inputs are valid");
      return;
    }
    System.exit(run(inputs));
  }

  private static int run(MeasurementInputs inputs) throws Exception {
    String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
    Path work =
        inputs.workDir() == null
            ? Files.createTempDirectory("off-measure-")
            : Files.createDirectories(Path.of(inputs.workDir()));
    List<MeasurementTable.Row> rows = new ArrayList<>();
    String call = null;
    for (MeasurementSet set : inputs.sets()) {
      long start = System.nanoTime();
      Path dir = Files.createTempDirectory(work, set.name() + "-");
      long total = -1;
      HeapLadder.Result result = null;
      String failure = null;
      int[] evaluations = {0};
      try {
        System.err.println("[measure] " + set + ": generating the set");
        total = GateSets.write(set, dir, GateSets.JWS_BYTES);
        if (total < MIN_TOTAL || total > MAX_TOTAL) {
          failure = "resolved bytes " + total + " outside 250 to 256 MiB";
        } else {
          ChildProbe probe = new ChildProbe(java, inputs.childClassPath(), dir, set);
          result =
              HeapLadder.search(
                  inputs.highestMib(),
                  inputs.timedRuns(),
                  heap -> {
                    evaluations[0]++;
                    return probe.run(heap);
                  });
          if (probe.call() != null) {
            call = probe.call();
          }
        }
      } finally {
        delete(dir);
      }
      long seconds = (System.nanoTime() - start) / 1_000_000_000;
      MeasurementTable.Row row =
          new MeasurementTable.Row(set, total, result, failure, seconds, evaluations[0]);
      System.err.println("[measure] " + MeasurementTable.row(row));
      rows.add(row);
    }
    List<String> failures = failures(rows, call);
    String table =
        MeasurementTable.render(
            inputs.targetName(), call, inputs.highestMib(), inputs.timedRuns(), rows, failures);
    System.out.print(table);
    if (inputs.out() != null) {
      Files.writeString(Path.of(inputs.out()), table, StandardCharsets.UTF_8);
    }
    for (String f : failures) {
      System.err.println("measure-memory: FAILED: " + f);
    }
    return failures.isEmpty() ? 0 : 1;
  }

  /**
   * Why the run fails: every failed evaluation (AC-3, EC-4) and, on a version with PROJ-18's
   * combined call, every set of {@link MeasurementSet#MUST_FIT_600} that does not complete at 600
   * MiB or hits the time limit (AC-2). M100 and L10 never fail it by their heap.
   *
   * @param rows the rows
   * @param call the call measured; {@code combined} means a version with PROJ-18
   * @return the reasons, empty if the run passes
   */
  static List<String> failures(List<MeasurementTable.Row> rows, @Nullable String call) {
    boolean withProj18 = "combined".equals(call);
    List<String> failures = new ArrayList<>();
    for (MeasurementTable.Row row : rows) {
      MeasurementSet set = row.set();
      HeapLadder.Result result = row.result();
      if (result == null) {
        failures.add(set + ": " + row.failure());
        continue;
      }
      if (result instanceof HeapLadder.Result.Failed f) {
        failures.add(set + " at " + MeasurementTable.mib(f.heapMib()) + ": " + f.reason());
        continue;
      }
      if (!withProj18 || !MeasurementSet.MUST_FIT_600.contains(set)) {
        continue;
      }
      switch (result) {
        case HeapLadder.Result.Smallest s when s.heapMib() <= HeapLadder.GATE -> {}
        case HeapLadder.Result.Smallest s ->
            failures.add(
                set + ": smallest heap " + MeasurementTable.mib(s.heapMib()) + " is above 600 MiB");
        case HeapLadder.Result.NotCompleted n ->
            failures.add(
                set
                    + ": does not complete at the highest heap "
                    + MeasurementTable.mib(n.highestMib()));
        case HeapLadder.Result.TimeLimitAt t ->
            failures.add(set + ": time limit at " + MeasurementTable.mib(t.heapMib()));
        case HeapLadder.Result.Failed f -> {}
      }
    }
    return failures;
  }

  private static void delete(Path dir) throws IOException {
    if (!Files.exists(dir)) {
      return;
    }
    try (Stream<Path> paths = Files.walk(dir)) {
      for (Path p : paths.sorted(Comparator.reverseOrder()).toList()) {
        Files.delete(p);
      }
    }
  }
}
