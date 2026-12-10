package org.openfitnessframework.off.core.memory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * The inputs of the measurement run (PROJ-20 AC-1): the target version, the sets (default: all
 * seven), the highest heap (default 4,096 MiB) and the number of timed runs (default 3), plus the
 * class path of the measured child JVM and where to write the table.
 *
 * @param targetName the target version as shown in the table
 * @param childClassPath the class path of the child JVM; empty for {@code --check}
 * @param sets the sets in the order given, without repetition
 * @param highestMib the highest heap
 * @param timedRuns the number of timed runs
 * @param out the file to write the table to, or {@code null}
 * @param workDir the folder for the generated sets, or {@code null} for the system's temp folder
 * @param checkOnly only check the inputs, measure nothing
 */
record MeasurementInputs(
    String targetName,
    String childClassPath,
    List<MeasurementSet> sets,
    int highestMib,
    int timedRuns,
    @Nullable String out,
    @Nullable String workDir,
    boolean checkOnly) {

  static final int DEFAULT_HIGHEST = 4096;
  static final int DEFAULT_RUNS = 3;

  static final String USAGE =
      "arguments: --target-name <name> --child-classpath <path> [--sets L100,M10,...]"
          + " [--max-heap <MiB>] [--runs <n>] [--out <file>] [--work-dir <dir>] [--check]";

  /**
   * Parses the command line. Every problem is reported at once (EC-3).
   *
   * @param args the arguments
   * @return the inputs
   * @throws IllegalArgumentException naming every input that is wrong
   */
  static MeasurementInputs parse(String... args) {
    List<String> problems = new ArrayList<>();
    String target = null;
    String classPath = null;
    String sets = "";
    String highest = String.valueOf(DEFAULT_HIGHEST);
    String runs = String.valueOf(DEFAULT_RUNS);
    String out = null;
    String workDir = null;
    boolean check = false;
    for (int i = 0; i < args.length; i++) {
      String arg = args[i];
      if (arg.equals("--check")) {
        check = true;
        continue;
      }
      if (i + 1 >= args.length) {
        problems.add("missing value for " + arg);
        break;
      }
      String value = args[++i];
      switch (arg) {
        case "--target-name" -> target = value;
        case "--child-classpath" -> classPath = value;
        case "--sets" -> sets = value;
        case "--max-heap" -> highest = value;
        case "--runs" -> runs = value;
        case "--out" -> out = value;
        case "--work-dir" -> workDir = value;
        default -> problems.add("unknown argument " + arg);
      }
    }
    if (target == null || target.isBlank()) {
      problems.add("--target-name is missing");
    }
    if (!check && (classPath == null || classPath.isBlank())) {
      problems.add("--child-classpath is missing");
    }
    List<MeasurementSet> chosen = sets(sets, problems);
    int highestMib = number("--max-heap", highest, problems);
    if (highestMib != Integer.MIN_VALUE
        && (highestMib < HeapLadder.MIN_HIGHEST
            || highestMib > HeapLadder.MAX_HIGHEST
            || highestMib % HeapLadder.STEP != 0)) {
      problems.add(
          String.format(
              Locale.ROOT,
              "--max-heap %d: the highest heap must be a multiple of %d MiB from %d to %d MiB",
              highestMib,
              HeapLadder.STEP,
              HeapLadder.MIN_HIGHEST,
              HeapLadder.MAX_HIGHEST));
    }
    int timedRuns = number("--runs", runs, problems);
    if (timedRuns != Integer.MIN_VALUE && timedRuns < 1) {
      problems.add("--runs " + timedRuns + ": the number of timed runs must be at least 1");
    }
    if (!problems.isEmpty()) {
      throw new IllegalArgumentException(String.join("; ", problems));
    }
    return new MeasurementInputs(
        java.util.Objects.requireNonNull(target),
        classPath == null ? "" : classPath,
        chosen,
        highestMib,
        timedRuns,
        out,
        workDir,
        check);
  }

  private static List<MeasurementSet> sets(String value, List<String> problems) {
    if (value.isBlank()) {
      return List.of(MeasurementSet.values());
    }
    List<MeasurementSet> chosen = new ArrayList<>();
    for (String name : value.split(",", -1)) {
      String trimmed = name.strip();
      MeasurementSet set = MeasurementSet.byName(trimmed);
      if (set == null) {
        problems.add(
            "--sets: unknown set \""
                + trimmed
                + "\" (known: "
                + String.join(", ", Arrays.stream(MeasurementSet.values()).map(Enum::name).toList())
                + ")");
      } else if (chosen.contains(set)) {
        problems.add("--sets: set " + trimmed + " is named twice");
      } else {
        chosen.add(set);
      }
    }
    return List.copyOf(chosen);
  }

  private static int number(String name, String value, List<String> problems) {
    try {
      return Integer.parseInt(value.strip());
    } catch (NumberFormatException e) {
      problems.add(name + " \"" + value + "\" is not a whole number");
      return Integer.MIN_VALUE;
    }
  }
}
