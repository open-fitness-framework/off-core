package org.openfitnessframework.off.core.memory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * The Markdown table of the measurement run (PROJ-20 AC-1): one row per set with the resolved
 * bytes, the smallest heap, the ratio and the wall time; the header names the target version, the
 * call, the highest heap and the number of timed runs.
 */
final class MeasurementTable {

  static final long MIB = 1_048_576L;

  /** The header line of the table; {@code --combine} of the script relies on it. */
  static final String COLUMNS = "| Set | Resolved bytes | Smallest heap | Ratio | Wall time (s) |";

  static final String SEPARATOR = "|-----|---:|---:|---:|---:|";

  private MeasurementTable() {}

  /**
   * One row of the table.
   *
   * @param set the set
   * @param resolvedBytes the resolved bytes of the set, or -1 if it was not generated
   * @param result the result of the search, or {@code null} if the set failed before it
   * @param failure why the set failed before the search, or {@code null}
   * @param seconds how long the set took (generation and search)
   * @param evaluations the number of child JVMs started
   */
  record Row(
      MeasurementSet set,
      long resolvedBytes,
      HeapLadder.@Nullable Result result,
      @Nullable String failure,
      long seconds,
      int evaluations) {}

  /**
   * The table.
   *
   * @param targetName the target version
   * @param call the call measured ({@code combined}, {@code evaluate}) or {@code null} if unknown
   * @param highestMib the highest heap
   * @param timedRuns the number of timed runs
   * @param rows the rows
   * @param failures why the run fails (AC-2, AC-3), empty if it passes
   * @return the Markdown text
   */
  static String render(
      String targetName,
      @Nullable String call,
      int highestMib,
      int timedRuns,
      List<Row> rows,
      List<String> failures) {
    StringBuilder b = new StringBuilder();
    b.append("### Memory measurement\n\n");
    b.append("Target version: ")
        .append(targetName)
        .append(" · call: ")
        .append(callName(call))
        .append(" · highest heap: ")
        .append(mib(highestMib))
        .append(" · timed runs: ")
        .append(timedRuns)
        .append("\n\n");
    b.append(COLUMNS).append('\n').append(SEPARATOR).append('\n');
    for (Row row : rows) {
      b.append(row(row)).append('\n');
    }
    b.append('\n');
    for (Row row : rows) {
      b.append(
          String.format(
              Locale.ROOT,
              "- %s: %d evaluation(s), %d min %d s%n",
              row.set(),
              row.evaluations(),
              row.seconds() / 60,
              row.seconds() % 60));
    }
    for (String failure : failures) {
      b.append("- **Failed:** ").append(failure).append('\n');
    }
    return b.toString();
  }

  static String callName(@Nullable String call) {
    if (call == null) {
      return "unknown";
    }
    return call.equals("combined")
        ? "combined call (`Evaluator.evaluateWithInventory`)"
        : "`Evaluator.evaluate`";
  }

  /** One row: set, resolved bytes, smallest heap, ratio, wall time. */
  static String row(Row row) {
    String resolved =
        row.resolvedBytes() < 0
            ? "not generated"
            : String.format(
                Locale.ROOT,
                "%,d (%.1f MiB)",
                row.resolvedBytes(),
                row.resolvedBytes() / (double) MIB);
    String smallest;
    String ratio;
    String wall;
    HeapLadder.Result result = row.result();
    if (result == null) {
      smallest = "failed: " + row.failure();
      ratio = "failed";
      wall = "failed";
    } else {
      switch (result) {
        case HeapLadder.Result.Smallest s -> {
          smallest = mib(s.heapMib());
          ratio = ratio(s.heapMib(), row.resolvedBytes());
          wall = String.format(Locale.ROOT, "%.1f", s.wallMillis() / 1000.0);
        }
        case HeapLadder.Result.NotCompleted n -> {
          smallest = "> " + mib(n.highestMib());
          ratio = "not completed";
          wall = "not completed";
        }
        case HeapLadder.Result.TimeLimitAt t -> {
          smallest = "time limit at " + mib(t.heapMib());
          ratio = smallest;
          wall = smallest;
        }
        case HeapLadder.Result.Failed f -> {
          smallest = "failed at " + mib(f.heapMib()) + ": " + f.reason();
          ratio = "failed";
          wall = "failed";
        }
      }
    }
    return "| " + row.set() + " | " + resolved + " | " + smallest + " | " + ratio + " | " + wall
        + " |";
  }

  /** (smallest heap − resolved bytes) / resolved bytes, two decimals. */
  static String ratio(int heapMib, long resolvedBytes) {
    BigDecimal heap = BigDecimal.valueOf(heapMib * MIB);
    BigDecimal resolved = BigDecimal.valueOf(resolvedBytes);
    return heap.subtract(resolved).divide(resolved, 2, RoundingMode.HALF_UP).toPlainString();
  }

  static String mib(int mib) {
    return String.format(Locale.ROOT, "%,d MiB", mib);
  }
}
