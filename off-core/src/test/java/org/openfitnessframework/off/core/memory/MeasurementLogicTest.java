package org.openfitnessframework.off.core.memory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.memory.HeapLadder.Outcome;
import org.openfitnessframework.off.core.memory.HeapLadder.Result;

/** The measurement run's own logic (PROJ-20): ladder, search, child results, table, inputs. */
class MeasurementLogicTest {

  /** A fake child: completes from {@code need} MiB, records every heap it is asked for. */
  private static final class Fake implements HeapLadder.Probe {
    final int need;
    final Map<Integer, Outcome> special;
    final List<Integer> calls = new ArrayList<>();

    Fake(int need) {
      this(need, Map.of());
    }

    Fake(int need, Map<Integer, Outcome> special) {
      this.need = need;
      this.special = special;
    }

    @Override
    public Outcome run(int heapMib) {
      calls.add(heapMib);
      Outcome o = special.get(heapMib);
      if (o != null) {
        return o;
      }
      return heapMib >= need ? new Outcome.Completed(heapMib * 10L) : new Outcome.OutOfMemory();
    }
  }

  // ---------------------------------------------------------------- ladder

  @Test
  @DisplayName("Heap ladder: 288 to the highest heap in 32 MiB steps, plus 600 between 576 and 608")
  void ladder() {
    assertThat(HeapLadder.ladder(608))
        .containsExactly(288, 320, 352, 384, 416, 448, 480, 512, 544, 576, 600, 608);
    List<Integer> big = HeapLadder.ladder(4096);
    assertThat(big.getFirst()).isEqualTo(288);
    assertThat(big.getLast()).isEqualTo(4096);
    assertThat(big).hasSize(10 + 1 + (4096 - 608) / 32 + 1).isSorted().doesNotHaveDuplicates();
    assertThatThrownBy(() -> HeapLadder.ladder(600)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> HeapLadder.ladder(4128)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> HeapLadder.ladder(1000)).isInstanceOf(IllegalArgumentException.class);
  }

  // ---------------------------------------------------------------- search

  /** The smallest heap by trying every step from the bottom. */
  private static Result linear(int highest, int need) {
    for (int heap : HeapLadder.ladder(highest)) {
      if (heap >= need) {
        return new Result.Smallest(heap, highest * 10L);
      }
    }
    return new Result.NotCompleted(highest);
  }

  @Test
  @DisplayName("Search: same result as trying every step from the bottom, 600 MiB tried first")
  void searchEqualsLinear() throws Exception {
    for (int highest : List.of(608, 1024, 2048, 4096)) {
      for (int need = 200; need <= highest + 64; need += 8) {
        Fake fake = new Fake(need);
        Result result = HeapLadder.search(highest, 3, fake);
        assertThat(result)
            .as("highest %d, need %d", highest, need)
            .isEqualTo(linear(highest, need));
        assertThat(fake.calls.getFirst()).isEqualTo(600);
        assertThat(fake.calls.size()).isLessThanOrEqualTo(1 + 3 + 7);
      }
    }
  }

  @Test
  @DisplayName("EC-2: a set that completes at 288 MiB has smallest heap 288 MiB")
  void ec2Lowest() throws Exception {
    assertThat(HeapLadder.search(2048, 1, new Fake(100)))
        .isEqualTo(new Result.Smallest(288, 20480));
  }

  @Test
  @DisplayName("EC-5: completes at 600 but not at 576 MiB → smallest heap 600 MiB")
  void ec5Gate() throws Exception {
    assertThat(HeapLadder.search(2048, 1, new Fake(590)))
        .isEqualTo(new Result.Smallest(600, 20480));
    assertThat(HeapLadder.search(2048, 1, new Fake(601)))
        .isEqualTo(new Result.Smallest(608, 20480));
  }

  @Test
  @DisplayName("EC-1: not complete at the highest heap → '> highest', no bisection")
  void ec1NotCompleted() throws Exception {
    Fake fake = new Fake(5000);
    assertThat(HeapLadder.search(2048, 3, fake)).isEqualTo(new Result.NotCompleted(2048));
    assertThat(fake.calls).containsExactly(600, 2048);
  }

  @Test
  @DisplayName("Wall time: median of the timed runs at the highest heap")
  void wallTimeMedian() throws Exception {
    List<Long> times = new ArrayList<>(List.of(30L, 10L, 20L));
    HeapLadder.Probe probe =
        heap ->
            heap == 2048 ? new Outcome.Completed(times.removeFirst()) : new Outcome.OutOfMemory();
    assertThat(HeapLadder.search(2048, 3, probe)).isEqualTo(new Result.Smallest(2048, 20));
    assertThat(HeapLadder.median(List.of(4L, 1L, 3L, 2L))).isEqualTo(2);
    assertThat(HeapLadder.median(List.of(7L))).isEqualTo(7);
  }

  @Test
  @DisplayName("EC-6: a time limit ends the search for the set, never counted as more heap")
  void ec6TimeLimit() throws Exception {
    Fake atGate = new Fake(300, Map.of(600, new Outcome.TimeLimit()));
    assertThat(HeapLadder.search(2048, 1, atGate)).isEqualTo(new Result.TimeLimitAt(600));
    assertThat(atGate.calls).containsExactly(600);

    Fake below = new Fake(300, Map.of(416, new Outcome.TimeLimit()));
    assertThat(HeapLadder.search(2048, 1, below)).isEqualTo(new Result.TimeLimitAt(416));
    assertThat(below.calls.getLast()).isEqualTo(416);

    Fake timed = new Fake(300, Map.of(2048, new Outcome.TimeLimit()));
    assertThat(HeapLadder.search(2048, 3, timed)).isEqualTo(new Result.TimeLimitAt(2048));
  }

  @Test
  @DisplayName("AC-3, EC-4: a failure ends the search with its reason, never 'needs more heap'")
  void failureStops() throws Exception {
    Fake fake = new Fake(300, Map.of(416, new Outcome.Failure("killed")));
    assertThat(HeapLadder.search(2048, 1, fake)).isEqualTo(new Result.Failed(416, "killed"));
    Fake nonMonotonic = new Fake(300, Map.of(2048, new Outcome.OutOfMemory()));
    assertThat(HeapLadder.search(2048, 1, nonMonotonic)).isInstanceOf(Result.Failed.class);
  }

  // ---------------------------------------------------------------- child results

  @Test
  @DisplayName("Child results: completed, out of memory, time limit, unexpected, exception, killed")
  void classify() {
    assertThat(
            ChildProbe.classify(
                true, 0, "MEASURE call=combined\nMEASURE outcome=expected millis=1234\n", 600))
        .isEqualTo(new Outcome.Completed(1234));
    assertThat(ChildProbe.classify(true, 3, "MEASURE outcome=oom\n", 600))
        .isEqualTo(new Outcome.OutOfMemory());
    assertThat(
            ChildProbe.classify(
                true, 1, "Exception in thread \"main\" java.lang.OutOfMemoryError: Java heap", 600))
        .isEqualTo(new Outcome.OutOfMemory());
    assertThat(ChildProbe.classify(false, -1, "", 600)).isEqualTo(new Outcome.TimeLimit());
    assertThat(ChildProbe.classify(true, 2, "MEASURE outcome=unexpected result not-fit\n", 600))
        .isEqualTo(new Outcome.Failure("unexpected decision: result not-fit"));
    assertThat(ChildProbe.classify(true, 4, "MEASURE outcome=exception java.io.IOException\n", 600))
        .isEqualTo(new Outcome.Failure("exception: java.io.IOException"));
    Outcome killed = ChildProbe.classify(true, 137, "MEASURE call=combined\n", 2048);
    assertThat(killed).isInstanceOf(Outcome.Failure.class);
    assertThat(((Outcome.Failure) killed).reason()).contains("2048 MiB", "killed", "signal 9");
    Outcome other = ChildProbe.classify(true, 1, "Error: could not find main class", 600);
    assertThat(((Outcome.Failure) other).reason()).contains("exit code 1", "main class");
  }

  // ---------------------------------------------------------------- table

  @Test
  @DisplayName("AC-1: table names target, call, highest heap and timed runs; one row per set")
  void table() {
    long resolved = 265_600_000L;
    List<MeasurementTable.Row> rows =
        List.of(
            new MeasurementTable.Row(
                MeasurementSet.L100, resolved, new Result.Smallest(448, 26_140), null, 190, 6),
            new MeasurementTable.Row(
                MeasurementSet.M100, resolved, new Result.NotCompleted(2048), null, 60, 2),
            new MeasurementTable.Row(
                MeasurementSet.M10, resolved, new Result.TimeLimitAt(608), null, 700, 3),
            new MeasurementTable.Row(MeasurementSet.L10, -1, null, "disk full", 1, 0));
    String table =
        MeasurementTable.render("`v0.2.0`", "evaluate", 2048, 1, rows, List.of("L10: disk full"));
    assertThat(table)
        .contains(
            "Target version: `v0.2.0` · call: `Evaluator.evaluate` · highest heap: 2,048 MiB"
                + " · timed runs: 1")
        .contains(MeasurementTable.COLUMNS + "\n" + MeasurementTable.SEPARATOR)
        .contains("| L100 | 265,600,000 (253.3 MiB) | 448 MiB | 0.77 | 26.1 |")
        .contains(
            "| M100 | 265,600,000 (253.3 MiB) | > 2,048 MiB | not completed | not completed |")
        .contains(
            "| M10 | 265,600,000 (253.3 MiB) | time limit at 608 MiB | time limit at 608 MiB |"
                + " time limit at 608 MiB |")
        .contains("| L10 | not generated | failed: disk full | failed | failed |")
        .contains("- L100: 6 evaluation(s), 3 min 10 s")
        .contains("- **Failed:** L10: disk full");
    assertThat(MeasurementTable.callName("combined")).contains("evaluateWithInventory");
    assertThat(MeasurementTable.callName(null)).isEqualTo("unknown");
    assertThat(
            MeasurementTable.row(
                new MeasurementTable.Row(
                    MeasurementSet.DUPLICATES, resolved, new Result.Failed(600, "x"), null, 1, 1)))
        .contains("failed at 600 MiB: x");
  }

  @Test
  @DisplayName("Ratio: (smallest heap − resolved bytes) / resolved bytes, two decimals")
  void ratio() {
    assertThat(MeasurementTable.ratio(512, 256L * MeasurementTable.MIB)).isEqualTo("1.00");
    assertThat(MeasurementTable.ratio(600, 250L * MeasurementTable.MIB)).isEqualTo("1.40");
  }

  // ---------------------------------------------------------------- AC-2

  private static MeasurementTable.Row row(MeasurementSet set, Result result) {
    return new MeasurementTable.Row(set, 265_600_000L, result, null, 1, 1);
  }

  @Test
  @DisplayName("AC-2: with PROJ-18 the five sets must complete at 600 MiB; M100 and L10 never fail")
  void ac2() {
    List<MeasurementTable.Row> rows =
        List.of(
            row(MeasurementSet.L100, new Result.Smallest(600, 1)),
            row(MeasurementSet.M10, new Result.Smallest(608, 1)),
            row(MeasurementSet.EXCLUDED, new Result.TimeLimitAt(600)),
            row(MeasurementSet.QUARANTINED, new Result.NotCompleted(2048)),
            row(MeasurementSet.DUPLICATES, new Result.Smallest(416, 1)),
            row(MeasurementSet.M100, new Result.NotCompleted(2048)),
            row(MeasurementSet.L10, new Result.TimeLimitAt(2048)));
    assertThat(MemoryMeasurement.failures(rows, "combined"))
        .containsExactly(
            "M10: smallest heap 608 MiB is above 600 MiB",
            "EXCLUDED: time limit at 600 MiB",
            "QUARANTINED: does not complete at the highest heap 2,048 MiB");
    assertThat(MemoryMeasurement.failures(rows, "evaluate")).isEmpty();
  }

  @Test
  @DisplayName("AC-3: a failed evaluation fails the run on every version, naming set and reason")
  void ac3() {
    List<MeasurementTable.Row> rows =
        List.of(
            row(MeasurementSet.M100, new Result.Failed(600, "unexpected decision: result not-fit")),
            new MeasurementTable.Row(MeasurementSet.L10, -1, null, "outside", 1, 0));
    assertThat(MemoryMeasurement.failures(rows, "evaluate"))
        .containsExactly("M100 at 600 MiB: unexpected decision: result not-fit", "L10: outside");
  }

  // ---------------------------------------------------------------- inputs

  @Test
  @DisplayName("AC-1: inputs with their defaults (all seven sets, 4,096 MiB, 3 timed runs)")
  void inputsDefaults() {
    MeasurementInputs in = MeasurementInputs.parse("--target-name", "x", "--child-classpath", "cp");
    assertThat(in.sets()).containsExactly(MeasurementSet.values());
    assertThat(in.highestMib()).isEqualTo(4096);
    assertThat(in.timedRuns()).isEqualTo(3);
    assertThat(in.checkOnly()).isFalse();
    MeasurementInputs given =
        MeasurementInputs.parse(
            "--target-name",
            "v0.2.0",
            "--child-classpath",
            "cp",
            "--sets",
            "M10, L100",
            "--max-heap",
            "2048",
            "--runs",
            "1",
            "--out",
            "t.md",
            "--work-dir",
            "w");
    assertThat(given.sets()).containsExactly(MeasurementSet.M10, MeasurementSet.L100);
    assertThat(given.highestMib()).isEqualTo(2048);
    assertThat(given.timedRuns()).isEqualTo(1);
    assertThat(given.out()).isEqualTo("t.md");
    assertThat(given.workDir()).isEqualTo("w");
    assertThat(MeasurementInputs.parse("--target-name", "x", "--check").checkOnly()).isTrue();
  }

  @Test
  @DisplayName("EC-3: wrong inputs fail before any evaluation, naming the input")
  void inputsWrong() {
    assertThatThrownBy(() ->
            MeasurementInputs.parse(
                "--target-name", "x", "--child-classpath", "cp", "--sets", "L100,XL"))
        .hasMessageContaining("unknown set \"XL\"");
    assertThatThrownBy(() ->
            MeasurementInputs.parse(
                "--target-name", "x", "--child-classpath", "cp", "--sets", "L100,L100"))
        .hasMessageContaining("named twice");
    assertThatThrownBy(() ->
            MeasurementInputs.parse(
                "--target-name", "x", "--child-classpath", "cp", "--max-heap", "1000"))
        .hasMessageContaining("--max-heap 1000");
    assertThatThrownBy(() ->
            MeasurementInputs.parse(
                "--target-name", "x", "--child-classpath", "cp", "--max-heap", "big"))
        .hasMessageContaining("--max-heap \"big\"");
    assertThatThrownBy(() ->
            MeasurementInputs.parse("--target-name", "x", "--child-classpath", "cp", "--runs", "0"))
        .hasMessageContaining("--runs 0");
    assertThatThrownBy(() -> MeasurementInputs.parse("--child-classpath", "cp", "--bogus", "1"))
        .hasMessageContaining("--target-name is missing")
        .hasMessageContaining("unknown argument --bogus");
    assertThatThrownBy(() -> MeasurementInputs.parse("--target-name", "x"))
        .hasMessageContaining("--child-classpath is missing");
    assertThatThrownBy(() -> MeasurementInputs.parse("--target-name"))
        .hasMessageContaining("missing value for --target-name");
  }
}
