package org.openfitnessframework.off.core.memory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Runs one evaluation of a set in a fresh JVM ({@link MeasureMain}) with {@code -Xmx<heap>m}, the
 * JDK's default garbage collector and no other memory option, as in the PROJ-18 gate. A child that
 * does not return within the time limit (10 minutes) is stopped.
 */
final class ChildProbe implements HeapLadder.Probe {

  /** The time limit of one evaluation, as in the PROJ-18 gate. */
  static final long TIME_LIMIT_MINUTES = 10;

  private static final Pattern CALL = Pattern.compile("MEASURE call=(\\w+)");
  private static final Pattern MILLIS = Pattern.compile("MEASURE outcome=expected millis=(\\d+)");

  private final String java;
  private final String classPath;
  private final Path setDir;
  private final MeasurementSet set;
  private final Path log;
  private @Nullable String call;

  /**
   * Creates a probe for one set.
   *
   * @param java the {@code java} executable
   * @param classPath the target version's off-core and its runtime dependencies, plus the test
   *     classes with {@link MeasureMain}
   * @param setDir the folder the set was generated into
   * @param set the set
   */
  ChildProbe(String java, String classPath, Path setDir, MeasurementSet set) {
    this.java = java;
    this.classPath = classPath;
    this.setDir = setDir;
    this.set = set;
    this.log = setDir.resolve("child.log");
  }

  /** The call the child made ({@code combined} or {@code evaluate}), once a child reported it. */
  @Nullable String call() {
    return call;
  }

  @Override
  public HeapLadder.Outcome run(int heapMib) throws InterruptedException {
    List<String> command = new ArrayList<>();
    command.add(java);
    command.add("-Xmx" + heapMib + "m");
    command.add("-cp");
    command.add(classPath);
    command.add(MeasureMain.class.getName());
    command.add(setDir.toString());
    command.add(set.name());
    long start = System.nanoTime();
    try {
      Process child =
          new ProcessBuilder(command)
              .redirectErrorStream(true)
              .redirectOutput(log.toFile())
              .start();
      boolean finished = child.waitFor(TIME_LIMIT_MINUTES, TimeUnit.MINUTES);
      if (!finished) {
        child.destroyForcibly().waitFor();
      }
      String output = Files.readString(log, StandardCharsets.UTF_8);
      Matcher m = CALL.matcher(output);
      if (m.find()) {
        call = m.group(1);
      }
      HeapLadder.Outcome outcome =
          classify(finished, finished ? child.exitValue() : -1, output, heapMib);
      System.err.printf(
          Locale.ROOT,
          "[measure] %s at %d MiB: %s (child JVM %d s)%n",
          set,
          heapMib,
          describe(outcome),
          (System.nanoTime() - start) / 1_000_000_000);
      return outcome;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * Classifies how a child ended.
   *
   * @param finished whether it returned within the time limit
   * @param exitCode its exit code (ignored if not finished)
   * @param output its standard output and error
   * @param heapMib its heap
   * @return the outcome
   */
  static HeapLadder.Outcome classify(boolean finished, int exitCode, String output, int heapMib) {
    if (!finished) {
      return new HeapLadder.Outcome.TimeLimit();
    }
    Matcher millis = MILLIS.matcher(output);
    if (exitCode == 0 && millis.find()) {
      return new HeapLadder.Outcome.Completed(Long.parseLong(millis.group(1)));
    }
    if (output.contains("MEASURE outcome=oom") || output.contains("OutOfMemoryError")) {
      return new HeapLadder.Outcome.OutOfMemory();
    }
    String line = resultLine(output);
    if (line != null && line.startsWith("MEASURE outcome=unexpected ")) {
      return new HeapLadder.Outcome.Failure(
          "unexpected decision: " + line.substring("MEASURE outcome=unexpected ".length()));
    }
    if (line != null && line.startsWith("MEASURE outcome=exception ")) {
      return new HeapLadder.Outcome.Failure(
          "exception: " + line.substring("MEASURE outcome=exception ".length()));
    }
    if (exitCode > 128) {
      return new HeapLadder.Outcome.Failure(
          String.format(
              Locale.ROOT,
              "the child JVM at %d MiB was killed from outside (exit code %d, signal %d) before it"
                  + " returned, for example by the memory limit of the machine or container; this"
                  + " machine cannot measure that heap",
              heapMib,
              exitCode,
              exitCode - 128));
    }
    return new HeapLadder.Outcome.Failure(
        "the child JVM at "
            + heapMib
            + " MiB ended with exit code "
            + exitCode
            + " without a result: "
            + tail(output));
  }

  private static @Nullable String resultLine(String output) {
    for (String line : output.lines().toList()) {
      if (line.startsWith("MEASURE outcome=")) {
        return line.strip();
      }
    }
    return null;
  }

  private static String tail(String output) {
    String stripped = output.strip().replace('\n', ' ');
    return stripped.isEmpty()
        ? "(no output)"
        : stripped.substring(Math.max(0, stripped.length() - 300));
  }

  private static String describe(HeapLadder.Outcome outcome) {
    return switch (outcome) {
      case HeapLadder.Outcome.Completed c ->
          String.format(Locale.ROOT, "completed, call %.1f s", c.millis() / 1000.0);
      case HeapLadder.Outcome.OutOfMemory o -> "out of memory";
      case HeapLadder.Outcome.TimeLimit t ->
          "time limit of " + TIME_LIMIT_MINUTES + " minutes, stopped";
      case HeapLadder.Outcome.Failure f -> "failed: " + f.reason();
    };
  }
}
