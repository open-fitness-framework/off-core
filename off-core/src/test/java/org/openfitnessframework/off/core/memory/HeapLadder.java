package org.openfitnessframework.off.core.memory;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The heap ladder and the search for the smallest heap of a set (PROJ-20, "Heap ladder", "Smallest
 * heap", "Wall time").
 *
 * <p>The search tries 600 MiB first, then makes the timed runs at the highest heap, then bisects
 * the remaining steps: below 600 MiB if the set completed there, above it otherwise. Under the
 * spec's assumption that a set that completes at a heap completes at every larger heap, the result
 * equals that of trying every step from the bottom. A child that hits the time limit ends the
 * search (EC-6); a failure (unexpected decision, exception, killed JVM) ends it too and is never
 * counted as needing more heap (AC-3, EC-4).
 */
final class HeapLadder {

  /** The lowest step of the ladder, in MiB. */
  static final int LOWEST = 288;

  /** The step between two heaps, in MiB. */
  static final int STEP = 32;

  /** The heap of the PROJ-18 gate ({@code -Xmx600m}), its own step of the ladder. */
  static final int GATE = 600;

  /** The smallest and largest allowed highest heap, in MiB. */
  static final int MIN_HIGHEST = 608;

  static final int MAX_HIGHEST = 4096;

  private HeapLadder() {}

  /** How one child JVM ended. */
  sealed interface Outcome {
    /** The expected decision was returned; {@code millis} from the call to its return. */
    record Completed(long millis) implements Outcome {}

    /** The child ran out of heap ({@link OutOfMemoryError}). */
    record OutOfMemory() implements Outcome {}

    /** The child did not return within the time limit and was stopped. */
    record TimeLimit() implements Outcome {}

    /** Any other end: another decision, an exception, a JVM killed from outside. */
    record Failure(String reason) implements Outcome {}
  }

  /** Runs one evaluation of a set in a fresh JVM with the given heap. */
  @FunctionalInterface
  interface Probe {
    Outcome run(int heapMib) throws InterruptedException;
  }

  /** The result of the search for one set. */
  sealed interface Result {
    /** The smallest heap at which the set completes, and the median wall time at the highest. */
    record Smallest(int heapMib, long wallMillis) implements Result {}

    /** The set does not complete at the highest heap (EC-1). */
    record NotCompleted(int highestMib) implements Result {}

    /** An evaluation hit the time limit at this heap; the search stopped there (EC-6). */
    record TimeLimitAt(int heapMib) implements Result {}

    /** An evaluation failed for another reason than memory or time (AC-3, EC-4). */
    record Failed(int heapMib, String reason) implements Result {}
  }

  /**
   * The ladder: 288 to the highest heap in steps of 32 MiB, plus 600 MiB between 576 and 608.
   *
   * @param highestMib the highest heap, a multiple of 32 from 608 to 4096
   * @return the heaps in ascending order
   */
  static List<Integer> ladder(int highestMib) {
    if (highestMib < MIN_HIGHEST || highestMib > MAX_HIGHEST || highestMib % STEP != 0) {
      throw new IllegalArgumentException("highest heap " + highestMib + " MiB");
    }
    List<Integer> heaps = new ArrayList<>();
    for (int heap = LOWEST; heap <= highestMib; heap += STEP) {
      if (heap > GATE && !heaps.contains(GATE)) {
        heaps.add(GATE);
      }
      heaps.add(heap);
    }
    return List.copyOf(heaps);
  }

  /**
   * Searches the smallest heap of a set.
   *
   * @param highestMib the highest heap
   * @param timedRuns the number of timed runs at the highest heap, at least 1
   * @param probe runs one evaluation
   * @return the result
   * @throws InterruptedException if interrupted while a child runs
   */
  static Result search(int highestMib, int timedRuns, Probe probe) throws InterruptedException {
    List<Integer> ladder = ladder(highestMib);
    int gate = ladder.indexOf(GATE);
    int last = ladder.size() - 1;

    Outcome atGate = probe.run(GATE);
    Result stop = stop(GATE, atGate);
    if (stop != null) {
      return stop;
    }
    boolean completesAtGate = atGate instanceof Outcome.Completed;

    List<Long> times = new ArrayList<>();
    for (int run = 0; run < timedRuns; run++) {
      Outcome timed = probe.run(highestMib);
      stop = stop(highestMib, timed);
      if (stop != null) {
        return stop;
      }
      if (timed instanceof Outcome.Completed c) {
        times.add(c.millis());
      } else if (completesAtGate) {
        return new Result.Failed(
            highestMib,
            "completed at "
                + GATE
                + " MiB but ran out of memory at "
                + highestMib
                + " MiB; the heap need is not monotonic");
      } else {
        return new Result.NotCompleted(highestMib);
      }
    }
    long wall = median(times);

    // invariant: the set does not complete at ladder[low] (or low = -1), completes at ladder[high]
    int low = completesAtGate ? -1 : gate;
    int high = completesAtGate ? gate : last;
    while (high - low > 1) {
      int mid = (low + high) >>> 1;
      int heap = ladder.get(mid);
      Outcome outcome = probe.run(heap);
      stop = stop(heap, outcome);
      if (stop != null) {
        return stop;
      }
      if (outcome instanceof Outcome.Completed) {
        high = mid;
      } else {
        low = mid;
      }
    }
    return new Result.Smallest(ladder.get(high), wall);
  }

  /** The result that ends the search, or {@code null} if the outcome is a memory answer. */
  private static @Nullable Result stop(int heap, Outcome outcome) {
    return switch (outcome) {
      case Outcome.TimeLimit t -> new Result.TimeLimitAt(heap);
      case Outcome.Failure f -> new Result.Failed(heap, f.reason());
      case Outcome.Completed c -> null;
      case Outcome.OutOfMemory o -> null;
    };
  }

  /** The median; for an even count the mean of the two middle values. */
  static long median(List<Long> values) {
    List<Long> sorted = new ArrayList<>(values);
    sorted.sort(null);
    int n = sorted.size();
    return n % 2 == 1 ? sorted.get(n / 2) : (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2;
  }
}
